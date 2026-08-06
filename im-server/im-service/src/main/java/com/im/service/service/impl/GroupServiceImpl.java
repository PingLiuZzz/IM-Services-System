package com.im.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.im.common.exception.BusinessException;
import com.im.common.protocol.WSMessage;
import com.im.netty.session.SessionManager;
import com.im.service.dto.GroupPermissionDTO;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImChatRoomMember;
import com.im.service.entity.ImGroupInviteLink;
import com.im.service.entity.ImGroupPermission;
import com.im.service.mapper.ImChatRoomMapper;
import com.im.service.mapper.ImChatRoomMemberMapper;
import com.im.service.mapper.ImGroupInviteLinkMapper;
import com.im.service.mapper.ImGroupPermissionMapper;
import com.im.service.service.IChatRoomService;
import com.im.service.service.IGroupService;
import com.im.service.service.IUserService;
import com.im.service.vo.GroupMemberVO;
import com.im.service.vo.GroupPermissionVO;
import com.im.service.vo.InviteLinkInfoVO;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service("groupService")
@RequiredArgsConstructor
public class GroupServiceImpl implements IGroupService {

    private static final String ROOM_MEMBERS_KEY = "im:room:members:";
    private static final String ROOM_MUTED_KEY = "im:room:muted:";

    private final ImChatRoomMapper chatRoomMapper;
    private final ImChatRoomMemberMapper memberMapper;
    private final IChatRoomService chatRoomService;
    private final IUserService userService;
    private final SessionManager sessionManager;
    private final StringRedisTemplate redisTemplate;
    private final ImGroupPermissionMapper permissionMapper;
    private final ImGroupInviteLinkMapper inviteLinkMapper;

    @Override
    @Transactional
    public ImChatRoom createGroup(Long creatorId, String name, List<Long> memberIds, String avatar) {
        ImChatRoom room = new ImChatRoom();
        room.setName(name);
        room.setRoomType(1);
        room.setCreatorId(creatorId);
        room.setAvatar(avatar != null ? avatar : "");
        room.setMaxMembers(500);
        room.setStatus(1);
        room.setMemberCount(0);
        chatRoomMapper.insert(room);

        // 插入默认权限配置
        for (int role : new int[]{0, 1}) {
            ImGroupPermission perm = new ImGroupPermission();
            perm.setRoomId(room.getId());
            perm.setRole(role);
            perm.setSendMedia(1);
            perm.setSendSticker(1);
            perm.setMentionAll(role == 1 ? 1 : 0);
            perm.setPinMessage(role == 1 ? 1 : 0);
            perm.setChangeInfo(role == 1 ? 1 : 0);
            perm.setInviteUser(1);
            perm.setKickUser(role == 1 ? 1 : 0);
            perm.setMuteUser(role == 1 ? 1 : 0);
            permissionMapper.insert(perm);
        }

        // 创建者为群主
        addMemberToRoom(room.getId(), creatorId, 2);

        // 添加其他成员
        long addedCount = 0;
        for (Long memberId : memberIds) {
            if (!memberId.equals(creatorId)) {
                addMemberToRoom(room.getId(), memberId, 0);
                addedCount++;
            }
        }

        int totalMembers = 1 + (int) addedCount;
        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, room.getId())
                        .set(ImChatRoom::getMemberCount, totalMembers)
        );
        room.setMemberCount(totalMembers);

        notifyGroup(room.getId(), creatorId + " 创建了群聊「" + name + "」");
        log.info("群聊已创建: roomId={}, creatorId={}, name={}", room.getId(), creatorId, name);
        return room;
    }

    @Override
    @Transactional
    public void dissolveGroup(Long roomId, Long operatorId) {
        ImChatRoom room = getValidGroupRoom(roomId);
        validateOwner(roomId, operatorId);

        room.setStatus(0);
        chatRoomMapper.updateById(room);

        List<Long> memberIds = chatRoomService.getRoomMemberIds(roomId);
        memberMapper.delete(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
        );
        for (Long memberId : memberIds) {
            chatRoomService.removeRoomMemberCache(roomId, memberId);
        }

        log.info("群聊已解散: roomId={}, operatorId={}", roomId, operatorId);
    }

    @Override
    @Transactional
    public void addMember(Long roomId, Long operatorId, Long newUserId) {
        getValidGroupRoom(roomId);
        checkPermission(roomId, operatorId, "invite_user", "您没有邀请用户的权限");

        Long count = memberMapper.selectCount(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
                        .eq(ImChatRoomMember::getUserId, newUserId)
        );
        if (count > 0) {
            throw new BusinessException("该用户已是群成员");
        }

        addMemberToRoom(roomId, newUserId, 0);
        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, roomId)
                        .setSql("member_count = member_count + 1")
        );

        String operatorName = getUserName(operatorId);
        String newUserName = getUserName(newUserId);
        notifyGroup(roomId, operatorName + " 邀请 " + newUserName + " 加入群聊");
    }

    @Override
    @Transactional
    public void removeMember(Long roomId, Long operatorId, Long targetUserId) {
        getValidGroupRoom(roomId);
        checkPermission(roomId, operatorId, "kick_user", "您没有移除成员的权限");
        validateNotOwner(roomId, targetUserId, "不能移除群主");

        // 管理员不能移除其他管理员（仅群主可以）
        ImChatRoomMember operator = findMember(roomId, operatorId);
        if (operator.getRole() == 1) {
            ImChatRoomMember target = findMember(roomId, targetUserId);
            if (target.getRole() >= 1) {
                throw new BusinessException("管理员不能移除其他管理员或群主");
            }
        }

        removeMemberFromRoom(roomId, targetUserId);
        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, roomId)
                        .setSql("member_count = member_count - 1")
        );

        String operatorName = getUserName(operatorId);
        String targetName = getUserName(targetUserId);
        notifyGroup(roomId, operatorName + " 将 " + targetName + " 移出群聊");
    }

    @Override
    @Transactional
    public void leaveGroup(Long roomId, Long userId) {
        getValidGroupRoom(roomId);
        validateNotOwner(roomId, userId, "群主不能退出群聊，请先转让群主或解散群");

        removeMemberFromRoom(roomId, userId);
        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, roomId)
                        .setSql("member_count = member_count - 1")
        );

        String userName = getUserName(userId);
        notifyGroup(roomId, userName + " 退出了群聊");
    }

    @Override
    public void setAdmin(Long roomId, Long operatorId, Long targetUserId, boolean isAdmin) {
        getValidGroupRoom(roomId);
        validateOwner(roomId, operatorId);

        ImChatRoomMember member = findMember(roomId, targetUserId);
        member.setRole(isAdmin ? 1 : 0);
        memberMapper.updateById(member);

        // 实时推送角色变更给所有在线成员，让前端更新本地状态
        notifyMemberRoleChanged(roomId, targetUserId, isAdmin ? 1 : 0);
    }

    @Override
    public List<GroupMemberVO> getGroupMembers(Long roomId) {
        getValidGroupRoom(roomId);
        List<ImChatRoomMember> members = memberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
        );

        return members.stream().map(m -> {
            var user = userService.getUserById(m.getUserId());
            return GroupMemberVO.builder()
                    .userId(m.getUserId())
                    .nickname(user != null ? user.getNickname() : "未知用户")
                    .avatar(user != null && user.getAvatar() != null ? user.getAvatar() : "")
                    .role(m.getRole())
                    .muted(m.getStatus() != null && m.getStatus() == 1)
                    .joinedAt(m.getJoinedAt().toString())
                    .build();
        }).toList();
    }

    @Override
    @Transactional
    public void updateGroupInfo(Long roomId, Long operatorId, String name, String avatar, String announcement) {
        getValidGroupRoom(roomId);
        checkPermission(roomId, operatorId, "change_info", "您没有修改群信息的权限");

        ImChatRoom room = chatRoomMapper.selectById(roomId);
        if (name != null) room.setName(name);
        if (avatar != null) room.setAvatar(avatar);
        if (announcement != null) room.setAnnouncement(announcement);
        chatRoomMapper.updateById(room);
    }

    @Override
    @Transactional
    public void transferOwner(Long roomId, Long currentOwnerId, Long newOwnerId) {
        getValidGroupRoom(roomId);
        validateOwner(roomId, currentOwnerId);
        if (currentOwnerId.equals(newOwnerId)) {
            throw new BusinessException("不能转让给自己");
        }

        ImChatRoomMember currentOwner = findMember(roomId, currentOwnerId);
        currentOwner.setRole(0);
        memberMapper.updateById(currentOwner);

        ImChatRoomMember newOwner = findMember(roomId, newOwnerId);
        newOwner.setRole(2);
        memberMapper.updateById(newOwner);

        chatRoomMapper.update(null,
                new LambdaUpdateWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getId, roomId)
                        .set(ImChatRoom::getCreatorId, newOwnerId)
        );

        String operatorName = getUserName(currentOwnerId);
        String newOwnerName = getUserName(newOwnerId);
        notifyGroup(roomId, operatorName + " 将群主转让给 " + newOwnerName);
    }

    @Override
    public void muteMember(Long roomId, Long operatorId, Long targetUserId, boolean mute) {
        getValidGroupRoom(roomId);
        checkPermission(roomId, operatorId, "mute_user", "您没有禁言成员的权限");
        validateNotOwner(roomId, targetUserId, "不能禁言群主");

        // 管理员不能禁言其他管理员（仅群主可以）
        ImChatRoomMember operator = findMember(roomId, operatorId);
        if (operator.getRole() == 1) {
            ImChatRoomMember target = findMember(roomId, targetUserId);
            if (target.getRole() >= 1) {
                throw new BusinessException("管理员不能禁言其他管理员");
            }
        }

        ImChatRoomMember member = findMember(roomId, targetUserId);
        // 使用 status 字段：0=正常，1=禁言
        member.setStatus(mute ? 1 : 0);
        memberMapper.updateById(member);

        // 同步 Redis 禁言缓存
        String mutedKey = ROOM_MUTED_KEY + roomId;
        if (mute) {
            redisTemplate.opsForSet().add(mutedKey, String.valueOf(targetUserId));
        } else {
            redisTemplate.opsForSet().remove(mutedKey, String.valueOf(targetUserId));
        }

        // 实时推送禁言状态变更给所有在线成员
        notifyMemberMuteChanged(roomId, targetUserId, mute);
    }

    private ImChatRoom getValidGroupRoom(Long roomId) {
        ImChatRoom room = chatRoomMapper.selectById(roomId);
        if (room == null || room.getStatus() != 1) {
            throw new BusinessException("群聊不存在或已解散");
        }
        if (room.getRoomType() != 1) {
            throw new BusinessException("该房间不是群聊");
        }
        return room;
    }

    private void validateOwner(Long roomId, Long userId) {
        ImChatRoomMember member = findMember(roomId, userId);
        if (member.getRole() != 2) {
            throw new BusinessException("仅群主可以执行此操作");
        }
    }

    private void validateAdminOrOwner(Long roomId, Long userId) {
        ImChatRoomMember member = findMember(roomId, userId);
        if (member.getRole() < 1) {
            throw new BusinessException("仅管理员或群主可以执行此操作");
        }
    }

    private void validateNotOwner(Long roomId, Long userId, String message) {
        ImChatRoomMember member = findMember(roomId, userId);
        if (member.getRole() == 2) {
            throw new BusinessException(message);
        }
    }

    /** 检查操作者是否拥有指定的细粒度权限（群主始终通过） */
    private void checkPermission(Long roomId, Long operatorId, String permField, String deniedMessage) {
        ImChatRoomMember operator = findMember(roomId, operatorId);
        // 群主始终拥有所有权限
        if (operator.getRole() == 2) return;
        // 管理员和普通成员需要查权限表
        ImGroupPermission perm = permissionMapper.selectOne(
                new LambdaQueryWrapper<ImGroupPermission>()
                        .eq(ImGroupPermission::getRoomId, roomId)
                        .eq(ImGroupPermission::getRole, operator.getRole())
        );
        if (perm == null) {
            throw new BusinessException(deniedMessage);
        }
        boolean allowed = switch (permField) {
            case "invite_user" -> perm.getInviteUser() != null && perm.getInviteUser() == 1;
            case "kick_user" -> perm.getKickUser() != null && perm.getKickUser() == 1;
            case "mute_user" -> perm.getMuteUser() != null && perm.getMuteUser() == 1;
            case "change_info" -> perm.getChangeInfo() != null && perm.getChangeInfo() == 1;
            case "send_media" -> perm.getSendMedia() != null && perm.getSendMedia() == 1;
            default -> true;
        };
        if (!allowed) {
            throw new BusinessException(deniedMessage);
        }
    }

    private ImChatRoomMember findMember(Long roomId, Long userId) {
        ImChatRoomMember member = memberMapper.selectOne(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
                        .eq(ImChatRoomMember::getUserId, userId)
        );
        if (member == null) {
            throw new BusinessException("不是该群的成员");
        }
        return member;
    }

    private void addMemberToRoom(Long roomId, Long userId, int role) {
        ImChatRoomMember member = new ImChatRoomMember();
        member.setRoomId(roomId);
        member.setUserId(userId);
        member.setRole(role);
        memberMapper.insert(member);
        chatRoomService.cacheRoomMember(roomId, userId);
    }

    private void removeMemberFromRoom(Long roomId, Long userId) {
        memberMapper.delete(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, roomId)
                        .eq(ImChatRoomMember::getUserId, userId)
        );
        chatRoomService.removeRoomMemberCache(roomId, userId);
        // 清除禁言缓存
        redisTemplate.opsForSet().remove(ROOM_MUTED_KEY + roomId, String.valueOf(userId));
    }

    private String getUserName(Long userId) {
        var user = userService.getUserById(userId);
        return user != null ? user.getNickname() : "用户" + userId;
    }

    private void notifyGroup(Long roomId, String content) {
        List<Long> memberIds = chatRoomService.getRoomMemberIds(roomId);
        WSMessage notification = WSMessage.builder()
                .type("GROUP_NOTIFY")
                .data(Map.of("roomId", roomId, "content", content))
                .timestamp(System.currentTimeMillis())
                .build();

        for (Long memberId : memberIds) {
            Channel channel = sessionManager.getChannel(memberId);
            if (channel != null && channel.isActive()) {
                channel.writeAndFlush(notification);
            }
        }
    }

    /**
     * 实时推送成员角色变更给所有在线成员
     */
    private void notifyMemberRoleChanged(Long roomId, Long targetUserId, int newRole) {
        List<Long> memberIds = chatRoomService.getRoomMemberIds(roomId);
        WSMessage message = WSMessage.builder()
                .type("MEMBER_ROLE_CHANGE")
                .data(Map.of("roomId", roomId, "userId", targetUserId, "role", newRole))
                .timestamp(System.currentTimeMillis())
                .build();

        for (Long memberId : memberIds) {
            Channel channel = sessionManager.getChannel(memberId);
            if (channel != null && channel.isActive()) {
                channel.writeAndFlush(message);
            }
        }
    }

    /**
     * 实时推送成员禁言状态变更给所有在线成员
     */
    private void notifyMemberMuteChanged(Long roomId, Long targetUserId, boolean muted) {
        List<Long> memberIds = chatRoomService.getRoomMemberIds(roomId);
        WSMessage message = WSMessage.builder()
                .type("MEMBER_MUTE_CHANGE")
                .data(Map.of("roomId", roomId, "userId", targetUserId, "muted", muted))
                .timestamp(System.currentTimeMillis())
                .build();

        for (Long memberId : memberIds) {
            Channel channel = sessionManager.getChannel(memberId);
            if (channel != null && channel.isActive()) {
                channel.writeAndFlush(message);
            }
        }
    }

    @Override
    public List<GroupPermissionVO> getGroupPermissions(Long roomId) {
        getValidGroupRoom(roomId);
        List<ImGroupPermission> list = permissionMapper.selectList(
            new LambdaQueryWrapper<ImGroupPermission>().eq(ImGroupPermission::getRoomId, roomId)
        );
        return list.stream().map(p -> GroupPermissionVO.builder()
            .role(p.getRole()).sendMedia(p.getSendMedia()).sendSticker(p.getSendSticker())
            .mentionAll(p.getMentionAll()).pinMessage(p.getPinMessage()).changeInfo(p.getChangeInfo())
            .inviteUser(p.getInviteUser()).kickUser(p.getKickUser()).muteUser(p.getMuteUser())
            .build()
        ).toList();
    }

    @Override
    public void updateGroupPermission(Long roomId, Long operatorId, GroupPermissionDTO dto) {
        getValidGroupRoom(roomId);
        validateOwner(roomId, operatorId);
        ImGroupPermission existing = permissionMapper.selectOne(
            new LambdaQueryWrapper<ImGroupPermission>()
                .eq(ImGroupPermission::getRoomId, roomId)
                .eq(ImGroupPermission::getRole, dto.getRole())
        );
        if (existing == null) {
            ImGroupPermission perm = new ImGroupPermission();
            perm.setRoomId(roomId);
            perm.setRole(dto.getRole());
            applyPermissionFields(perm, dto);
            permissionMapper.insert(perm);
        } else {
            applyPermissionFields(existing, dto);
            permissionMapper.updateById(existing);
        }
    }

    private void applyPermissionFields(ImGroupPermission perm, GroupPermissionDTO dto) {
        if (dto.getSendMedia() != null) perm.setSendMedia(dto.getSendMedia());
        if (dto.getSendSticker() != null) perm.setSendSticker(dto.getSendSticker());
        if (dto.getMentionAll() != null) perm.setMentionAll(dto.getMentionAll());
        if (dto.getPinMessage() != null) perm.setPinMessage(dto.getPinMessage());
        if (dto.getChangeInfo() != null) perm.setChangeInfo(dto.getChangeInfo());
        if (dto.getInviteUser() != null) perm.setInviteUser(dto.getInviteUser());
        if (dto.getKickUser() != null) perm.setKickUser(dto.getKickUser());
        if (dto.getMuteUser() != null) perm.setMuteUser(dto.getMuteUser());
    }

    @Override
    public ImGroupInviteLink createInviteLink(Long roomId, Long creatorId, String name, LocalDateTime expireAt, Integer maxUses) {
        getValidGroupRoom(roomId);
        checkPermission(roomId, creatorId, "invite_user", "您没有创建邀请链接的权限");

        ImGroupInviteLink link = new ImGroupInviteLink();
        link.setRoomId(roomId);
        link.setCreatorId(creatorId);
        link.setToken(UUID.randomUUID().toString().replace("-", "").substring(0, 24));
        link.setName(name);
        link.setExpireAt(expireAt);
        link.setMaxUses(maxUses);
        link.setUsedCount(0);
        inviteLinkMapper.insert(link);
        return link;
    }

    @Override
    public List<ImGroupInviteLink> getInviteLinks(Long roomId) {
        List<ImGroupInviteLink> links = inviteLinkMapper.selectList(
                new LambdaQueryWrapper<ImGroupInviteLink>()
                        .eq(ImGroupInviteLink::getRoomId, roomId)
                        .orderByDesc(ImGroupInviteLink::getCreatedAt)
        );
        LocalDateTime now = LocalDateTime.now();
        for (ImGroupInviteLink link : links) {
            link.setExpired(link.getExpireAt() != null && link.getExpireAt().isBefore(now));
        }
        return links;
    }

    @Override
    public void revokeInviteLink(String token) {
        inviteLinkMapper.update(null, new LambdaUpdateWrapper<ImGroupInviteLink>()
                .eq(ImGroupInviteLink::getToken, token)
                .set(ImGroupInviteLink::getRevoked, true)
        );
    }

    @Override
    @Transactional
    public ImChatRoom joinByInviteLink(String token, Long userId) {
        ImGroupInviteLink link = inviteLinkMapper.selectOne(
                new LambdaQueryWrapper<ImGroupInviteLink>()
                        .eq(ImGroupInviteLink::getToken, token)
        );
        if (link == null) throw new BusinessException(404, "邀请链接不存在");

        // 校验是否已撤销
        if (link.getRevoked() != null && link.getRevoked()) {
            throw new BusinessException(400, "邀请链接已被撤销");
        }

        // 校验过期
        if (link.getExpireAt() != null && link.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException(400, "邀请链接已过期");
        }
        // 校验使用次数
        if (link.getMaxUses() != null && link.getUsedCount() >= link.getMaxUses()) {
            throw new BusinessException(400, "邀请链接已达最大使用次数");
        }

        // 更新使用次数
        inviteLinkMapper.update(null, new LambdaUpdateWrapper<ImGroupInviteLink>()
                .eq(ImGroupInviteLink::getId, link.getId())
                .setSql("used_count = used_count + 1"));

        // 加入群聊
        ImChatRoom room = chatRoomMapper.selectById(link.getRoomId());
        if (room == null || room.getStatus() != 1) {
            throw new BusinessException("群聊不存在或已解散");
        }

        // 检查是否已是群成员，避免重复加入和重复系统通知
        ImChatRoomMember existingMember = memberMapper.selectOne(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getRoomId, room.getId())
                        .eq(ImChatRoomMember::getUserId, userId)
        );
        if (existingMember != null) {
            throw new BusinessException("你已经是该群的成员");
        }

        chatRoomService.joinRoom(room.getId(), userId);

        String userName = getUserName(userId);
        notifyGroup(room.getId(), userName + " 通过邀请链接加入了群聊");

        return room;
    }

    @Override
    public InviteLinkInfoVO getInviteLinkInfo(String token, Long userId) {
        ImGroupInviteLink link = inviteLinkMapper.selectOne(
                new LambdaQueryWrapper<ImGroupInviteLink>()
                        .eq(ImGroupInviteLink::getToken, token)
        );
        if (link == null) {
            throw new BusinessException(404, "邀请链接不存在");
        }

        boolean revoked = link.getRevoked() != null && link.getRevoked();
        boolean expired = link.getExpireAt() != null && link.getExpireAt().isBefore(LocalDateTime.now());

        ImChatRoom room = chatRoomMapper.selectById(link.getRoomId());
        String groupName = room != null ? room.getName() : "未知群聊";
        Integer memberCount = room != null ? room.getMemberCount() : 0;
        String groupAvatar = room != null && room.getAvatar() != null ? room.getAvatar() : "";

        // 判断当前用户是否已是群成员
        boolean isMember = false;
        if (userId != null) {
            Long count = memberMapper.selectCount(
                    new LambdaQueryWrapper<ImChatRoomMember>()
                            .eq(ImChatRoomMember::getRoomId, link.getRoomId())
                            .eq(ImChatRoomMember::getUserId, userId)
            );
            isMember = count > 0;
        }

        return InviteLinkInfoVO.builder()
                .token(token)
                .name(link.getName())
                .expireAt(link.getExpireAt())
                .expired(expired)
                .revoked(revoked)
                .maxUses(link.getMaxUses())
                .usedCount(link.getUsedCount())
                .roomId(link.getRoomId())
                .groupName(groupName)
                .memberCount(memberCount)
                .groupAvatar(groupAvatar)
                .isMember(isMember)
                .build();
    }
}
