package com.im.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.im.common.exception.BusinessException;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImChatRoomMember;
import com.im.service.entity.ImMessage;
import com.im.service.entity.ImRoomReadState;
import com.im.service.entity.ImUser;
import com.im.service.mapper.ImChatRoomMapper;
import com.im.service.mapper.ImChatRoomMemberMapper;
import com.im.service.mapper.ImMessageMapper;
import com.im.service.mapper.ImRoomReadStateMapper;
import com.im.service.mapper.ImUserMapper;
import com.im.service.service.IChatRoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

@Slf4j
@Service("chatRoomService")
@RequiredArgsConstructor
public class ChatRoomServiceImpl implements IChatRoomService {

    private static final String ROOM_MEMBERS_KEY = "im:room:members:";

    private final ImChatRoomMapper chatRoomMapper;
    private final ImChatRoomMemberMapper memberMapper;
    private final ImMessageMapper messageMapper;
    private final ImUserMapper userMapper;
    private final ImRoomReadStateMapper readStateMapper;
    private final StringRedisTemplate redisTemplate;
    private final TransactionTemplate transactionTemplate;

    @Override
    public List<ImChatRoom> listPublicRooms(Long userId) {
        List<ImChatRoom> rooms = chatRoomMapper.selectList(
                new LambdaQueryWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getRoomType, 0)
                        .eq(ImChatRoom::getStatus, 1)
        );
        populateLastMessage(rooms, userId);
        return rooms;
    }

    @Override
    public List<ImChatRoom> listUserRooms(Long userId) {
        List<ImChatRoomMember> members = memberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getUserId, userId)
                        .ne(ImChatRoomMember::getHidden, 1)
        );
        log.info("[diagnose] listUserRooms userId={}, 成员记录数={}, 关联roomIds={}",
                userId, members.size(), members.stream().map(m -> String.valueOf(m.getRoomId())).toList());
        if (members.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = members.stream().map(ImChatRoomMember::getRoomId).toList();
        List<ImChatRoom> rooms = chatRoomMapper.selectList(
                new LambdaQueryWrapper<ImChatRoom>()
                        .in(ImChatRoom::getId, roomIds)
                        .eq(ImChatRoom::getStatus, 1)
        );
        log.info("[diagnose] listUserRooms userId={}, 查到房间数={}, rooms={}",
                userId, rooms.size(), rooms.stream().map(r -> String.valueOf(r.getId()) + "(" + r.getName() + ",type=" + r.getRoomType() + ")").toList());
        populateLastMessage(rooms, userId);
        populateFriendName(rooms, userId);
        populateUnreadCount(rooms, userId);
        return rooms;
    }

    /** 为私聊房间填充对方昵称（来自 im_user 表，与好友关系无关） */
    private void populateFriendName(List<ImChatRoom> rooms, Long userId) {
        for (ImChatRoom room : rooms) {
            if (room.getRoomType() != 2) continue;
            String name = room.getName();
            if (name == null || !name.startsWith("private_")) continue;
            String[] parts = name.split("_");
            if (parts.length != 3) continue;
            Long otherUserId = parts[1].equals(String.valueOf(userId))
                    ? Long.parseLong(parts[2])
                    : Long.parseLong(parts[1]);
            ImUser otherUser = userMapper.selectById(otherUserId);
            if (otherUser != null && otherUser.getNickname() != null) {
                room.setFriendName(otherUser.getNickname());
            }
        }
    }

    private void populateLastMessage(List<ImChatRoom> rooms, Long userId) {
        for (ImChatRoom room : rooms) {
            ImMessage lastMsg = messageMapper.selectOne(
                    new LambdaQueryWrapper<ImMessage>()
                            .eq(ImMessage::getReceiverId, room.getId())
                            .orderByDesc(ImMessage::getCreatedAt)
                            .last("LIMIT 1")
            );
            if (lastMsg != null) {
                String preview = buildLastMessagePreview(lastMsg, room, userId);
                room.setLastMessage(preview);
                room.setLastMessageTime(lastMsg.getCreatedAt());
            }
        }
    }

    @Override
    @Transactional
    public void joinRoom(Long roomId, Long userId) {
        ImChatRoom room = chatRoomMapper.selectById(roomId);
        if (room == null) {
            throw new BusinessException("聊天室不存在");
        }

        // 检查是否已是成员
        Long memberCount = memberMapper.selectCount(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
                        .eq(ImChatRoomMember::getUserId, userId)
        );
        if (memberCount > 0) {
            return;
        }

        // 校验房间容量
        if (room.getMaxMembers() != null && room.getMaxMembers() > 0) {
            Long currentCount = memberMapper.selectCount(
                    new LambdaQueryWrapper<ImChatRoomMember>()
                            .eq(ImChatRoomMember::getRoomId, roomId)
            );
            if (currentCount >= room.getMaxMembers()) {
                throw new BusinessException("房间人数已达上限");
            }
        }

        ImChatRoomMember member = new ImChatRoomMember();
        member.setRoomId(roomId);
        member.setUserId(userId);
        member.setRole(0);
        memberMapper.insert(member);

        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, roomId)
                        .setSql("member_count = member_count + 1")
        );

        cacheRoomMember(roomId, userId);
    }

    @Override
    public ImChatRoom getOrCreatePrivateRoom(Long userIdA, Long userIdB) {
        // 确保 userIdA < userIdB，避免重复查询
        Long minId = Math.min(userIdA, userIdB);
        Long maxId = Math.max(userIdA, userIdB);
        String roomName = "private_" + minId + "_" + maxId;

        // 先尝试查询已存在的私聊房间
        ImChatRoom existingRoom = findPrivateRoom(roomName);
        if (existingRoom != null) {
            // 房间已存在，确保双方都是成员（防止历史脏数据导致某人不是成员）
            ensureRoomMember(existingRoom.getId(), userIdA);
            ensureRoomMember(existingRoom.getId(), userIdB);
            log.info("私聊房间已存在: roomId={}, roomName={}, userA={}, userB={}", existingRoom.getId(), roomName, userIdA, userIdB);
            return existingRoom;
        }

        // 不存在则创建：使用 TransactionTemplate 包裹，INSERT 失败时外层仍可重试查询
        try {
            return transactionTemplate.execute(status -> {
                // 二次检查：事务内再次确认不存在
                ImChatRoom room = findPrivateRoom(roomName);
                if (room != null) {
                    return room;
                }

                room = new ImChatRoom();
                room.setName(roomName);
                room.setRoomType(2);
                room.setCreatorId(minId);
                room.setMemberCount(2);
                room.setMaxMembers(2);
                room.setStatus(1);
                chatRoomMapper.insert(room);

                addRoomMember(room.getId(), userIdA, 0);
                addRoomMember(room.getId(), userIdB, 0);

                log.info("私聊房间已创建: roomId={}, userA={}, userB={}", room.getId(), userIdA, userIdB);
                return room;
            });
        } catch (DuplicateKeyException e) {
            // 唯一约束冲突：另一并发事务已创建成功，直接查询返回
            log.info("私聊房间并发创建冲突，重新查询: roomName={}", roomName);
            ImChatRoom concurrentRoom = findPrivateRoom(roomName);
            if (concurrentRoom != null) {
                // 并发创建后同样确保双方都是成员
                ensureRoomMember(concurrentRoom.getId(), userIdA);
                ensureRoomMember(concurrentRoom.getId(), userIdB);
                return concurrentRoom;
            }
            throw new BusinessException("创建私聊房间失败");
        }
    }

    /** 确保用户是房间成员，如果不是则添加（防止历史脏数据导致成员缺失） */
    private void ensureRoomMember(Long roomId, Long userId) {
        Long count = memberMapper.selectCount(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
                        .eq(ImChatRoomMember::getUserId, userId)
        );
        if (count == 0) {
            log.info("补全缺失成员: roomId={}, userId={}", roomId, userId);
            addRoomMember(roomId, userId, 0);
        }
    }

    private ImChatRoom findPrivateRoom(String roomName) {
        return chatRoomMapper.selectOne(
                new LambdaQueryWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getName, roomName)
                        .eq(ImChatRoom::getRoomType, 2)
                        .eq(ImChatRoom::getStatus, 1)
        );
    }

    @Override
    public List<Long> getRoomMemberIds(Long roomId) {
        List<ImChatRoomMember> members = memberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
        );
        return members.stream().map(ImChatRoomMember::getUserId).toList();
    }

    @Override
    public ImChatRoom getRoom(Long roomId) {
        return chatRoomMapper.selectById(roomId);
    }

    private void addRoomMember(Long roomId, Long userId, int role) {
        ImChatRoomMember member = new ImChatRoomMember();
        member.setRoomId(roomId);
        member.setUserId(userId);
        member.setRole(role);
        memberMapper.insert(member);
        cacheRoomMember(roomId, userId);
    }

    @Override
    public void cacheRoomMember(Long roomId, Long userId) {
        redisTemplate.opsForSet().add(ROOM_MEMBERS_KEY + roomId, String.valueOf(userId));
    }

    @Override
    public void removeRoomMemberCache(Long roomId, Long userId) {
        redisTemplate.opsForSet().remove(ROOM_MEMBERS_KEY + roomId, String.valueOf(userId));
    }

    @Override
    @Transactional
    public void leaveRoom(Long roomId, Long userId) {
        ImChatRoom room = chatRoomMapper.selectById(roomId);
        if (room == null || room.getStatus() == 0) {
            throw new BusinessException("聊天室不存在");
        }

        int deleted = memberMapper.delete(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
                        .eq(ImChatRoomMember::getUserId, userId)
        );
        if (deleted == 0) {
            return;
        }

        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, roomId)
                        .setSql("member_count = GREATEST(member_count - 1, 0)")
        );

        removeRoomMemberCache(roomId, userId);
        log.info("用户离开聊天室: roomId={}, userId={}, roomType={}", roomId, userId, room.getRoomType());
    }

    /**
     * 构建会话列表最后消息预览（Telegram 风格）
     */
    private String buildLastMessagePreview(ImMessage msg, ImChatRoom room, Long currentUserId) {
        boolean isFromMe = msg.getSenderId().equals(currentUserId);
        String preview = formatMessagePreview(msg);
        if (isFromMe) {
            return "你: " + preview;
        }
        if (room.getRoomType() == 2) {
            return preview;
        }
        String senderName = getSenderNickname(msg.getSenderId());
        return senderName + ": " + preview;
    }

    private String formatMessagePreview(ImMessage msg) {
        int msgType = msg.getMsgType() != null ? msg.getMsgType() : 0;
        return switch (msgType) {
            case 1 -> "[图片]";
            case 2 -> "[文件]";
            case 3 -> "[语音消息]";
            case 4 -> "[视频]";
            default -> msg.getContent();
        };
    }

    private String getSenderNickname(Long senderId) {
        ImUser sender = userMapper.selectById(senderId);
        return sender != null ? sender.getNickname() : "用户" + senderId;
    }

    /** 为每个房间填充当前用户的未读消息数 */
    private void populateUnreadCount(List<ImChatRoom> rooms, Long userId) {
        for (ImChatRoom room : rooms) {
            int count = readStateMapper.countUnread(room.getId(), userId);
            room.setUnreadCount(count);
        }
    }

    /** 标记用户在某房间的已读位置（更新 last_read_id） */
    public void markAsRead(Long roomId, Long userId, Long lastReadMsgId) {
        ImRoomReadState state = readStateMapper.selectOne(
                new LambdaQueryWrapper<ImRoomReadState>()
                        .eq(ImRoomReadState::getUserId, userId)
                        .eq(ImRoomReadState::getRoomId, roomId)
        );
        if (state == null) {
            state = new ImRoomReadState();
            state.setUserId(userId);
            state.setRoomId(roomId);
            state.setLastReadId(lastReadMsgId);
            readStateMapper.insert(state);
        } else if (state.getLastReadId() == null || lastReadMsgId > state.getLastReadId()) {
            state.setLastReadId(lastReadMsgId);
            readStateMapper.updateById(state);
        }
    }

    @Override
    public void hideRoom(Long roomId, Long userId) {
        memberMapper.update(null, new LambdaUpdateWrapper<ImChatRoomMember>()
                .eq(ImChatRoomMember::getRoomId, roomId)
                .eq(ImChatRoomMember::getUserId, userId)
                .set(ImChatRoomMember::getHidden, 1)
        );
    }

    @Override
    public void unhideRoom(Long roomId, Long userId) {
        memberMapper.update(null, new LambdaUpdateWrapper<ImChatRoomMember>()
                .eq(ImChatRoomMember::getRoomId, roomId)
                .eq(ImChatRoomMember::getUserId, userId)
                .set(ImChatRoomMember::getHidden, 0)
        );
    }

    @Override
    public List<ImChatRoom> listHiddenRooms(Long userId) {
        List<ImChatRoomMember> members = memberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getUserId, userId)
                        .eq(ImChatRoomMember::getHidden, 1)
        );
        if (members.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = members.stream().map(ImChatRoomMember::getRoomId).toList();
        List<ImChatRoom> rooms = chatRoomMapper.selectList(
                new LambdaQueryWrapper<ImChatRoom>()
                        .in(ImChatRoom::getId, roomIds)
                        .eq(ImChatRoom::getStatus, 1)
        );
        populateLastMessage(rooms, userId);
        populateFriendName(rooms, userId);
        populateUnreadCount(rooms, userId);
        return rooms;
    }
}
