package com.im.service.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.common.protocol.WSMessage;
import com.im.netty.event.UserOfflineEvent;
import com.im.netty.session.SessionManager;
import com.im.service.entity.ImFriend;
import com.im.service.mapper.ImFriendMapper;
import com.im.service.service.IUserService;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 用户离线事件监听器 —— 处理 WebSocket 连接断开后的善后逻辑。
 *
 * 与 UserOnlineListener 的区别：
 * - UserOnlineListener 处理"上线 → 通知好友 + 关联会话 + 缓存房间成员"
 * - UserOfflineListener 处理"离线 → 更新 lastSeen + 通知好友"
 *
 * 离线的处理比上线简单，因为：
 * - 不需要双向通知好友（对方已经在线了，通知他们下线就行）
 * - 不需要缓存操作（Redis 中的房间成员会通过 TTL 或下次上线时重建）
 * - SessionManager.unbind() 中已经完成了 Channel 映射的清理，这里只需做业务通知
 *
 * 注意：不主动清理 Redis 中的房间成员缓存，因为用户可能短暂断线后立即重连，
 * 频繁删建缓存的开销大于短暂的数据不准确。如果用户长时间离线，Redis TTL 会自然清理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserOfflineListener {

    private final ImFriendMapper friendMapper;
    private final SessionManager sessionManager;
    private final IUserService userService;

    /**
     * 处理用户离线事件。
     *
     * 处理顺序：先更新 lastSeen，再通知好友。顺序很重要 ——
     * 如果先通知好友再更新 lastSeen，好友可能在收到通知后立即查看该用户资料，
     * 此时 lastSeen 还是旧值，造成"明明显示离线但最后在线时间不是刚才"的矛盾。
     */
    @EventListener
    public void handleUserOffline(UserOfflineEvent event) {
        Long userId = event.getUserId();

        // 更新 lastSeen 为当前时间 —— 这样好友看到的"最后在线"就是准确的断线时间
        userService.updateLastSeen(userId);

        try {
            List<ImFriend> friendRecords = friendMapper.selectList(
                    new LambdaQueryWrapper<ImFriend>().eq(ImFriend::getUserId, userId)
            );
            WSMessage offlineMsg = WSMessage.builder()
                    .type("USER_OFFLINE")
                    // 离线消息只传 userId，不传 nickname —— 前端已有好友列表缓存，
                    // 根据 userId 即可更新对应好友的在线状态图标
                    .data(Map.of("userId", userId))
                    .timestamp(System.currentTimeMillis())
                    .build();

            for (ImFriend friendRecord : friendRecords) {
                Channel friendChannel = sessionManager.getChannel(friendRecord.getFriendId());
                if (friendChannel != null && friendChannel.isActive()) {
                    friendChannel.writeAndFlush(offlineMsg);
                }
            }
        } catch (Exception e) {
            log.error("广播离线状态失败: userId={}", userId, e);
        }
    }
}
