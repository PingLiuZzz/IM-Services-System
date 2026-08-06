package com.im.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.common.exception.BusinessException;
import com.im.common.protocol.WSMessage;
import com.im.netty.session.SessionManager;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImChatRoomMember;
import com.im.service.entity.ImFriend;
import com.im.service.entity.ImFriendRequest;
import com.im.service.entity.ImUser;
import com.im.service.mapper.ImChatRoomMapper;
import com.im.service.mapper.ImChatRoomMemberMapper;
import com.im.service.mapper.ImFriendMapper;
import com.im.service.mapper.ImFriendRequestMapper;
import com.im.service.mapper.ImUserMapper;
import com.im.service.service.IFriendService;
import com.im.service.service.IUserService;
import com.im.service.vo.CommonGroupVO;
import com.im.service.vo.FriendRequestStatusVO;
import com.im.service.vo.FriendRequestVO;
import com.im.service.vo.FriendVO;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Slf4j
@Service("friendService")
@RequiredArgsConstructor
public class FriendServiceImpl implements IFriendService {

    private final ImFriendMapper friendMapper;
    private final ImFriendRequestMapper requestMapper;
    private final IUserService userService;
    private final SessionManager sessionManager;
    private final ImChatRoomMapper chatRoomMapper;
    private final ImChatRoomMemberMapper chatRoomMemberMapper;
    private final ImUserMapper userMapper;

    @Override
    public List<ImUser> searchUsers(String keyword, Long currentUserId, int limit) {
        List<ImUser> allUsers = userService.searchByKeyword(keyword, limit + 10);
        List<Long> friendIds = getFriendIds(currentUserId);
        return allUsers.stream()
                .filter(u -> !u.getId().equals(currentUserId))
                .filter(u -> !friendIds.contains(u.getId()))
                .limit(limit)
                .toList();
    }

    @Override
    @Transactional
    public void sendFriendRequest(Long fromUserId, Long toUserId, String message) {
        if (fromUserId.equals(toUserId)) {
            throw new BusinessException("不能添加自己为好友");
        }
        if (userService.getUserById(toUserId) == null) {
            throw new BusinessException("目标用户不存在");
        }
        if (areFriends(fromUserId, toUserId)) {
            throw new BusinessException("已经是好友了");
        }

        // 隐私校验：检查目标用户的 whoCanAddMe 设置
        ImUser targetUser = userMapper.selectById(toUserId);
        if (targetUser != null) {
            int setting = targetUser.getWhoCanAddMe() != null ? targetUser.getWhoCanAddMe() : 0;
            if (setting == 2) {
                throw new BusinessException("对方不允许任何人添加好友");
            }
            if (setting == 1) {
                int commonGroups = getCommonGroupCount(fromUserId, toUserId);
                if (commonGroups == 0) {
                    throw new BusinessException("对方仅允许共同群聊成员添加好友");
                }
            }
        }

        Long pendingCount = requestMapper.selectCount(
                new LambdaQueryWrapper<ImFriendRequest>()
                        .eq(ImFriendRequest::getFromUserId, fromUserId)
                        .eq(ImFriendRequest::getToUserId, toUserId)
                        .eq(ImFriendRequest::getStatus, 0)
        );
        if (pendingCount > 0) {
            throw new BusinessException("已发送过好友请求，请等待对方处理");
        }

        ImFriendRequest request = new ImFriendRequest();
        request.setFromUserId(fromUserId);
        request.setToUserId(toUserId);
        request.setMessage(message != null ? message : "");
        request.setStatus(0);
        requestMapper.insert(request);

        notifyFriendRequest(toUserId, fromUserId, request.getId());
        log.info("好友请求已发送: from={} to={}", fromUserId, toUserId);
    }

    @Override
    public List<FriendRequestVO> listPendingRequests(Long userId) {
        List<ImFriendRequest> requests = requestMapper.selectList(
                new LambdaQueryWrapper<ImFriendRequest>()
                        .eq(ImFriendRequest::getToUserId, userId)
                        .eq(ImFriendRequest::getStatus, 0)
                        .orderByDesc(ImFriendRequest::getCreatedAt)
        );
        return requests.stream().map(req -> {
            ImUser fromUser = userService.getUserById(req.getFromUserId());
            return FriendRequestVO.builder()
                    .id(req.getId())
                    .fromUserId(req.getFromUserId())
                    .fromNickname(fromUser != null ? fromUser.getNickname() : "未知用户")
                    .fromAvatar(fromUser != null && fromUser.getAvatar() != null ? fromUser.getAvatar() : "")
                    .message(req.getMessage() != null ? req.getMessage() : "")
                    .createdAt(req.getCreatedAt().toString())
                    .build();
        }).toList();
    }

    @Override
    @Transactional
    public void acceptRequest(Long requestId, Long currentUserId) {
        ImFriendRequest request = requestMapper.selectById(requestId);
        if (request == null) {
            throw new BusinessException("好友请求不存在");
        }
        if (!request.getToUserId().equals(currentUserId)) {
            throw new BusinessException("无权处理此请求");
        }
        if (request.getStatus() != 0) {
            throw new BusinessException("该请求已处理");
        }

        request.setStatus(1);
        requestMapper.updateById(request);
        addFriendPair(request.getFromUserId(), request.getToUserId());

        // 通知请求方其好友请求已被同意，以便实时刷新通讯录
        notifyFriendAccepted(request.getFromUserId(), currentUserId);

        log.info("好友请求已同意: from={} to={}", request.getFromUserId(), currentUserId);
    }

    @Override
    public void rejectRequest(Long requestId, Long currentUserId) {
        ImFriendRequest request = requestMapper.selectById(requestId);
        if (request == null) {
            throw new BusinessException("好友请求不存在");
        }
        if (!request.getToUserId().equals(currentUserId)) {
            throw new BusinessException("无权处理此请求");
        }
        request.setStatus(2);
        requestMapper.updateById(request);
    }

    @Override
    public List<FriendVO> listFriends(Long userId) {
        List<ImFriend> friends = friendMapper.selectList(
                new LambdaQueryWrapper<ImFriend>()
                        .eq(ImFriend::getUserId, userId)
        );
        if (friends.isEmpty()) {
            return List.of();
        }

        List<Long> friendIds = friends.stream().map(ImFriend::getFriendId).toList();
        List<ImUser> users = userService.getUsersByIds(friendIds);

        return users.stream().map(user -> {
            String remark = friends.stream()
                    .filter(f -> f.getFriendId().equals(user.getId()))
                    .map(ImFriend::getRemark)
                    .findFirst().orElse("");
            return FriendVO.builder()
                    .friendId(user.getId())
                    .nickname(user.getNickname())
                    .avatar(user.getAvatar() != null ? user.getAvatar() : "")
                    .remark(remark)
                    .online(sessionManager.isOnline(user.getId()))
                    .bio(user.getBio() != null ? user.getBio() : "")
                    .lastSeenAt(user.getLastSeenAt() != null ? user.getLastSeenAt().toString() : "")
                    .build();
        }).toList();
    }

    @Override
    @Transactional
    public void deleteFriend(Long userId, Long friendId) {
        friendMapper.delete(
                new LambdaQueryWrapper<ImFriend>()
                        .eq(ImFriend::getUserId, userId)
                        .eq(ImFriend::getFriendId, friendId)
        );
        friendMapper.delete(
                new LambdaQueryWrapper<ImFriend>()
                        .eq(ImFriend::getUserId, friendId)
                        .eq(ImFriend::getFriendId, userId)
        );
        log.info("好友关系已删除: userId={} friendId={}", userId, friendId);
    }

    @Override
    public boolean areFriends(Long userIdA, Long userIdB) {
        return friendMapper.selectCount(
                new LambdaQueryWrapper<ImFriend>()
                        .eq(ImFriend::getUserId, userIdA)
                        .eq(ImFriend::getFriendId, userIdB)
        ) > 0;
    }

    @Override
    public List<FriendVO> getOnlineFriends(Long userId) {
        return listFriends(userId).stream()
                .filter(f -> Boolean.TRUE.equals(f.getOnline()))
                .toList();
    }

    @Override
    public int getCommonGroupCount(Long userIdA, Long userIdB) {
        return getCommonGroups(userIdA, userIdB).size();
    }

    @Override
    public List<CommonGroupVO> getCommonGroups(Long userIdA, Long userIdB) {
        List<ImChatRoomMember> membershipsA = chatRoomMemberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .eq(ImChatRoomMember::getUserId, userIdA)
        );
        List<Long> roomIdsA = membershipsA.stream()
                .map(ImChatRoomMember::getRoomId)
                .toList();

        if (roomIdsA.isEmpty()) return List.of();

        List<ImChatRoomMember> membershipsB = chatRoomMemberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>()
                        .in(ImChatRoomMember::getRoomId, roomIdsA)
                        .eq(ImChatRoomMember::getUserId, userIdB)
        );

        List<Long> commonRoomIds = membershipsB.stream()
                .map(ImChatRoomMember::getRoomId)
                .toList();

        if (commonRoomIds.isEmpty()) return List.of();

        List<ImChatRoom> rooms = chatRoomMapper.selectBatchIds(commonRoomIds);
        return rooms.stream()
                .filter(r -> r.getRoomType() == 1 && r.getStatus() == 1)
                .map(r -> CommonGroupVO.builder()
                        .id(r.getId())
                        .name(r.getName() != null ? r.getName() : "")
                        .avatar(r.getAvatar() != null ? r.getAvatar() : "")
                        .memberCount(r.getMemberCount())
                        .build())
                .toList();
    }

    private void addFriendPair(Long userIdA, Long userIdB) {
        ImFriend forward = new ImFriend();
        forward.setUserId(userIdA);
        forward.setFriendId(userIdB);
        friendMapper.insert(forward);

        ImFriend reverse = new ImFriend();
        reverse.setUserId(userIdB);
        reverse.setFriendId(userIdA);
        friendMapper.insert(reverse);
    }

    private List<Long> getFriendIds(Long userId) {
        return friendMapper.selectList(
                new LambdaQueryWrapper<ImFriend>()
                        .eq(ImFriend::getUserId, userId)
        ).stream().map(ImFriend::getFriendId).toList();
    }

    private void notifyFriendRequest(Long targetUserId, Long fromUserId, Long requestId) {
        Channel channel = sessionManager.getChannel(targetUserId);
        if (channel != null && channel.isActive()) {
            ImUser fromUser = userService.getUserById(fromUserId);
            WSMessage notification = WSMessage.builder()
                    .type("FRIEND_REQUEST")
                    .data(Map.of(
                            "requestId", requestId,
                            "fromUserId", fromUserId,
                            "fromNickname", fromUser != null ? fromUser.getNickname() : ""
                    ))
                    .timestamp(System.currentTimeMillis())
                    .build();
            channel.writeAndFlush(notification);
        }
    }

    /** 通知请求方其好友请求已被同意 */
    private void notifyFriendAccepted(Long fromUserId, Long acceptedByUserId) {
        Channel channel = sessionManager.getChannel(fromUserId);
        if (channel != null && channel.isActive()) {
            ImUser acceptedByUser = userService.getUserById(acceptedByUserId);
            WSMessage notification = WSMessage.builder()
                    .type("FRIEND_ACCEPTED")
                    .data(Map.of(
                            "friendId", acceptedByUserId,
                            "nickname", acceptedByUser != null ? acceptedByUser.getNickname() : ""
                    ))
                    .timestamp(System.currentTimeMillis())
                    .build();
            channel.writeAndFlush(notification);
        }
    }

    @Override
    public FriendRequestStatusVO getFriendRequestStatus(Long currentUserId, Long targetUserId) {
        // 查询我发出的待处理请求
        ImFriendRequest sent = requestMapper.selectOne(
            new LambdaQueryWrapper<ImFriendRequest>()
                .eq(ImFriendRequest::getFromUserId, currentUserId)
                .eq(ImFriendRequest::getToUserId, targetUserId)
                .eq(ImFriendRequest::getStatus, 0)
                .last("LIMIT 1")
        );
        if (sent != null) {
            return FriendRequestStatusVO.builder().status(1).requestId(sent.getId()).build();
        }
        // 查询我收到的待处理请求
        ImFriendRequest received = requestMapper.selectOne(
            new LambdaQueryWrapper<ImFriendRequest>()
                .eq(ImFriendRequest::getFromUserId, targetUserId)
                .eq(ImFriendRequest::getToUserId, currentUserId)
                .eq(ImFriendRequest::getStatus, 0)
                .last("LIMIT 1")
        );
        if (received != null) {
            return FriendRequestStatusVO.builder().status(2).requestId(received.getId()).build();
        }
        return FriendRequestStatusVO.builder().status(0).build();
    }
}
