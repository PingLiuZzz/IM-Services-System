package com.im.service.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.im.common.protocol.WSMessage;
import com.im.netty.event.UserOnlineEvent;
import com.im.netty.session.SessionManager;
import com.im.service.entity.ImChatRoomMember;
import com.im.service.entity.ImFriend;
import com.im.service.entity.ImUser;
import com.im.service.entity.ImUserSession;
import com.im.service.mapper.ImChatRoomMemberMapper;
import com.im.service.mapper.ImFriendMapper;
import com.im.service.mapper.ImUserMapper;
import com.im.service.mapper.ImUserSessionMapper;
import com.im.service.service.IUserService;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 用户上线事件监听器 —— 处理用户 WebSocket 连接建立后的所有后续逻辑。
 *
 * 职责拆分：
 * 用户上线事件由 im-netty 模块的 AuthHandler 发布，但具体处理逻辑全部放在
 * im-service 层，因为处理逻辑需要访问数据库（好友关系、用户信息、会话记录等）。
 * 通过 Spring Event 机制实现模块解耦：AuthHandler 只管"用户已上线"这一事实，
 * "上线后该做什么"由监听器负责。
 *
 * 处理链路：
 * 1. 更新 lastSeen → 记录最后在线时间（用于隐私设置中的"最后在线"展示）
 * 2. 关联设备会话 → 将 Channel 与 im_user_session 记录关联
 * 3. 缓存房间成员关系 → 防止 Redis 重启后缓存丢失导致群聊消息广播失败
 * 4. 双向通知在线状态 → 告知好友"我上线了"，同时告知我"哪些好友在线"
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserOnlineListener {

    private static final String ROOM_MEMBERS_KEY = "im:room:members:";
    // 此 Key 必须与 AuthHandler 中定义的 TOKEN_HASH_KEY 完全一致，否则无法读取
    private static final AttributeKey<String> TOKEN_HASH_KEY = AttributeKey.valueOf("tokenHash");

    private final ImFriendMapper friendMapper;
    private final ImUserMapper userMapper;
    private final ImChatRoomMemberMapper memberMapper;
    private final ImUserSessionMapper sessionMapper;
    private final SessionManager sessionManager;
    private final StringRedisTemplate redisTemplate;
    private final IUserService userService;

    @EventListener
    public void handleUserOnline(UserOnlineEvent event) {
        Long userId = event.getUserId();
        Channel channel = event.getChannel();

        // 1. 更新最后在线时间 —— 即使用户离线才需要 lastSeen，上线时也更新一次，表示"刚刚在线"
        userService.updateLastSeen(userId);

        // 2. 关联设备会话：通过 channel 上存储的 tokenHash 查找 sessionId，完成 Channel ↔ Session 关联
        linkSessionToChannel(userId, channel);

        // 3. 用户上线时重新缓存其所有房间成员关系。
        // 必要性：Redis 重启后所有缓存都会丢失，如果不在上线时重建，群聊消息广播将因
        // 找不到房间成员列表而无法推送给其他成员。每次上线重建是最简单的容错方案。
        cacheUserRoomMemberships(userId);

        try {
            // 查找该用户的所有好友关系（以 userId 为起点）
            List<ImFriend> friendRecords = friendMapper.selectList(
                    new LambdaQueryWrapper<ImFriend>().eq(ImFriend::getUserId, userId)
            );
            if (friendRecords.isEmpty()) return;

            ImUser me = userMapper.selectById(userId);
            String myNickname = me != null ? me.getNickname() : "";
            WSMessage onlineMsg = WSMessage.builder()
                    .type("USER_ONLINE")
                    .data(Map.of("userId", userId, "nickname", myNickname))
                    .timestamp(System.currentTimeMillis())
                    .build();

            // 4. 双向通知：告知在线好友"我上线了"，同时告知刚上线的用户"哪些好友在线"
            for (ImFriend friendRecord : friendRecords) {
                try {
                    Channel friendChannel = sessionManager.getChannel(friendRecord.getFriendId());
                    if (friendChannel != null && friendChannel.isActive()) {
                        // 向在线好友推送"我上线了"
                        friendChannel.writeAndFlush(onlineMsg);
                        // 同时向刚上线的用户推送"该好友在线"（双向通知保证双方状态一致）
                        ImUser friendUser = userMapper.selectById(friendRecord.getFriendId());
                        WSMessage friendOnlineMsg = WSMessage.builder()
                                .type("USER_ONLINE")
                                .data(Map.of("userId", friendRecord.getFriendId(),
                                        "nickname", friendUser != null ? friendUser.getNickname() : ""))
                                .timestamp(System.currentTimeMillis())
                                .build();
                        channel.writeAndFlush(friendOnlineMsg);
                    }
                } catch (Exception e) {
                    // 单个好友通知失败不影响其他好友 —— 消息推送是尽最大努力交付（best-effort）
                    log.warn("通知好友上线失败: userId={}, friendId={}", userId, friendRecord.getFriendId(), e);
                }
            }
        } catch (Exception e) {
            log.error("广播在线状态失败: userId={}", userId, e);
        }
    }

    /**
     * 跨模块会话关联 —— 连接"登录时创建的 session 记录"与"WebSocket 连接"。
     *
     * 关联路径：
     * HTTP 登录 → tokenHash 存入 Redis (AuthServiceImpl)
     *     ↓
     * WebSocket 握手 → tokenHash 存入 Channel 属性 (AuthHandler)
     *     ↓
     * 本方法 → 从 Channel 属性读 tokenHash → Redis 查 sessionId → SessionManager 注册映射
     *
     * 这样设计的原因是 im-netty 和 im-service 是两个独立模块，不能互相导入 Mapper。
     * Redis 作为唯一的共享中间件承担了"桥梁"角色。
     */
    private void linkSessionToChannel(Long userId, Channel channel) {
        try {
            String tokenHash = channel.attr(TOKEN_HASH_KEY).get();
            if (tokenHash == null) {
                log.debug("channel 上未找到 tokenHash: userId={}", userId);
                return;
            }
            // 通过 Redis 查找登录时保存的 tokenHash → sessionId 映射
            String sessionIdStr = redisTemplate.opsForValue().get("im:session:" + tokenHash);
            if (sessionIdStr == null) {
                log.debug("Redis 中未找到 tokenHash 对应的 session: tokenHash={}", tokenHash);
                return;
            }
            Long sessionId = Long.parseLong(sessionIdStr);
            // 更新 last_active 时间戳，用于设备管理页面的"最后活跃"展示
            sessionMapper.update(null,
                    new LambdaUpdateWrapper<ImUserSession>()
                            .eq(ImUserSession::getId, sessionId)
                            .set(ImUserSession::getLastActive, LocalDateTime.now())
            );
            // 将 sessionId 注册到 SessionManager，使 closeSession() 可按会话 ID 关闭连接
            sessionManager.registerSession(sessionId, channel);
            log.info("会话关联成功: sessionId={}, userId={}", sessionId, userId);
        } catch (Exception e) {
            // 关联失败不影响主流程 —— 用户已在线，可以正常收发消息
            log.warn("关联会话失败: userId={}", userId, e);
        }
    }

    /**
     * 将用户加入的所有房间的成员关系写入 Redis 缓存（Set 结构）。
     *
     * 为什么需要缓存：群聊消息广播时需要快速查询"某个房间有哪些成员"。
     * 如果每次都查 MySQL，高并发群聊场景下数据库会成为瓶颈。
     * Redis Set 的 SISMEMBER 操作是 O(1)，适合高频查询。
     *
     * 为什么上线时重建而非持久化：Redis 可能因重启、内存淘汰等原因丢失数据。
     * 依赖 RDB/AOF 持久化增加了运维复杂度。每次上线重建是最简单的容错方案，
     * 且用户上线频率远低于消息广播频率，重建的性能开销可忽略。
     */
    private void cacheUserRoomMemberships(Long userId) {
        List<ImChatRoomMember> memberships = memberMapper.selectList(
                new LambdaQueryWrapper<ImChatRoomMember>().eq(ImChatRoomMember::getUserId, userId)
        );
        String userIdStr = String.valueOf(userId);
        for (ImChatRoomMember membership : memberships) {
            // 将 userId 添加到房间成员 Set，群聊广播时用于遍历在线成员
            redisTemplate.opsForSet().add(ROOM_MEMBERS_KEY + membership.getRoomId(), userIdStr);
            // 缓存禁言状态到独立 Set —— 禁言检查发生在消息发送频率最高的路径上，
            // 用独立 key 避免每次发消息都要遍历整个成员列表查找 status 字段
            if (membership.getStatus() != null && membership.getStatus() == 1) {
                redisTemplate.opsForSet().add("im:room:muted:" + membership.getRoomId(), userIdStr);
            }
        }
        log.info("缓存房间成员关系: userId={}, 房间数={}", userId, memberships.size());
    }
}
