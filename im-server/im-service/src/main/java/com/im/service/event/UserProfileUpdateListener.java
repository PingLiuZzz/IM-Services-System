package com.im.service.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.common.protocol.WSMessage;
import com.im.netty.event.UserProfileUpdatedEvent;
import com.im.netty.session.SessionManager;
import com.im.service.entity.ImFriend;
import com.im.service.mapper.ImFriendMapper;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 用户资料变更广播监听器。
 *
 * 触发条件：用户在 UserController.updateProfile() 中修改了昵称或头像时，
 * 发布 {@link UserProfileUpdatedEvent} 事件，由本监听器处理。
 *
 * 为什么只广播昵称和头像变更：
 * 这两个字段在所有展示场景中都会用到 —— 好友列表、聊天窗口、群成员列表等。
 * 如果不实时推送，各客户端显示的昵称/头像将与服务端不同步，造成用户体验割裂。
 * 而 bio、email、gender 等字段只在"个人资料页"加载，无需广播。
 *
 * 双向关系查询说明：
 * IM 系统中好友关系是双向存储的（A 加 B 为好友 → im_friend 表中有 (userId=A, friendId=B)
 * 和 (userId=B, friendId=A) 两条记录）。UserController 发布事件时通过"查 friendId = userId
 * 的所有记录"找到所有把当前用户加为好友的人 —— 这些人需要收到资料变更通知。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserProfileUpdateListener {

    private final ImFriendMapper friendMapper;
    private final SessionManager sessionManager;

    /**
     * 处理资料更新事件，向所有在线好友推送变更后的昵称和头像。
     *
     * 推送的数据只包含 userId、nickname、avatar 三个字段 ——
     * 好友客户端已有完整的联系人缓存，根据 userId 更新对应字段即可，
     * 不需要重新拉取整个用户资料。
     */
    @EventListener
    public void handleProfileUpdated(UserProfileUpdatedEvent event) {
        Long userId = event.getUserId();
        try {
            // 双向关系的"反向查询"：找出所有将 userId 标记为好友的人。
            // 例如 A 的好友列表包含 B，则 im_friend 表中有 (userId=A, friendId=B)，
            // 当 B 修改资料时，需要找到 friendId=B 的所有记录 → 即所有把 B 加为好友的人。
            List<ImFriend> reverseFriends = friendMapper.selectList(
                    new LambdaQueryWrapper<ImFriend>().eq(ImFriend::getFriendId, userId)
            );

            WSMessage msg = WSMessage.builder()
                    .type("USER_PROFILE_UPDATED")
                    .data(Map.of(
                            "userId", String.valueOf(userId),
                            // 只传变更的字段，不传整个用户对象 —— 减小消息体积，降低带宽消耗
                            "nickname", event.getNickname() != null ? event.getNickname() : "",
                            "avatar", event.getAvatar() != null ? event.getAvatar() : ""
                    ))
                    .timestamp(System.currentTimeMillis())
                    .build();

            int sent = 0;
            for (ImFriend f : reverseFriends) {
                Channel channel = sessionManager.getChannel(f.getUserId());
                if (channel != null && channel.isActive()) {
                    channel.writeAndFlush(msg);
                    sent++;
                }
            }
            log.info("资料变更广播完成: userId={}, 通知好友数={}", userId, sent);
        } catch (Exception e) {
            log.error("广播资料变更失败: userId={}", userId, e);
        }
    }
}
