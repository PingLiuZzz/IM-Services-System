package com.im.netty.session;

import com.im.netty.event.UserOfflineEvent;
import io.netty.channel.Channel;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.util.concurrent.GlobalEventExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 连接会话管理器 —— IM 系统的核心连接池。
 *
 * 设计决策：
 * - 使用双向 Map（userId ↔ Channel）以支持 O(1) 双向查询：根据用户找连接、根据连接找用户。
 * - 用户映射（userChannelMap/channelUserMap）与会话映射（sessionChannelMap/channelSessionMap）分离，
 *   因为一个用户可能拥有多个设备会话，但该用户对应的 Netty Channel 同时只会有一个活跃连接。
 * - 所有写操作使用 {@code synchronized} 实例锁保护，而非细粒度锁（如 per-user lock），
 *   原因：IM 场景下同一用户快速重连时，旧 Channel 的 close 回调和新 Channel 的 bind 可能并发到达，
 *   实例级锁简单可靠，且连接建立/断开频率远低于消息转发频率，不会成为瓶颈。
 * - 使用 Netty 的 {@link ChannelGroup} 统一管理所有活跃连接，方便批量广播。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SessionManager {

    private final ApplicationEventPublisher eventPublisher;

    // 全局 Channel 组，用于批量操作（如广播系统通知）
    private final ChannelGroup channelGroup = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

    // 用户与 Channel 的双向映射 —— 满足"按用户发消息"和"按 Channel 找用户"两种查询方向
    private final Map<Long, Channel> userChannelMap = new ConcurrentHashMap<>();
    private final Map<String, Long> channelUserMap = new ConcurrentHashMap<>();

    // 设备会话（session）与 Channel 的双向映射 —— 支持多设备登录时的会话级别管理（如强制下线某设备）
    private final Map<Long, Channel> sessionChannelMap = new ConcurrentHashMap<>();
    private final Map<String, Long> channelSessionMap = new ConcurrentHashMap<>();

    /**
     * 绑定用户与 Channel 的关联。
     *
     * 使用 {@code synchronized} 保证原子性，防止快速重连时的竞态条件：
     * 场景：用户 A 在设备 1 断线，设备 2 立即重连。设备 1 的 close 回调中的 unbind()
     * 可能与设备 2 的新 bind() 并发执行。如果不加锁，可能出现新绑定被旧 unbind 误删的情况。
     */
    public synchronized void bind(Long userId, Channel channel) {
        String channelId = channel.id().asLongText();
        Channel existing = userChannelMap.get(userId);

        // 同一个 Channel 重复绑定，直接返回
        if (existing != null && existing.id().equals(channel.id())) {
            return;
        }

        // 不同 Channel，移除旧绑定关系并关闭旧连接
        if (existing != null) {
            String oldChannelId = existing.id().asLongText();
            channelUserMap.remove(oldChannelId);
            if (existing.isActive()) {
                existing.close();
            }
        }

        // 先 put 新映射，再 add 到 channelGroup —— 确保靠前的操作为后续的 close 回调做好准备
        userChannelMap.put(userId, channel);
        channelUserMap.put(channelId, userId);
        channelGroup.add(channel);

        log.info("用户上线: userId={}, channelId={}, 当前在线人数={}",
                userId, channel.id().asShortText(), userChannelMap.size());
    }

    /**
     * 注册设备会话与 Channel 的关联。
     *
     * 在 WebSocket 认证成功后的 {@link UserOnlineListener} 中调用。
     * 与会话映射解耦的原因是：一个用户可能有多个设备登录（多 session），
     * 但 user ↔ channel 只维护一条映射（代表该用户当前 WebSocket 连接），
     * 而 session ↔ channel 映射用于更细粒度的"关闭某个设备连接"操作。
     */
    public synchronized void registerSession(Long sessionId, Channel channel) {
        String channelId = channel.id().asLongText();
        Channel existing = sessionChannelMap.get(sessionId);
        if (existing != null && existing.id().equals(channel.id())) {
            return;
        }
        if (existing != null) {
            String oldChannelId = existing.id().asLongText();
            channelSessionMap.remove(oldChannelId);
        }
        sessionChannelMap.put(sessionId, channel);
        channelSessionMap.put(channelId, sessionId);
    }

    /** 关闭指定会话的 WebSocket 连接 */
    public synchronized void closeSession(Long sessionId) {
        Channel channel = sessionChannelMap.remove(sessionId);
        if (channel != null) {
            channelSessionMap.remove(channel.id().asLongText());
            if (channel.isActive()) {
                channel.close();
                log.info("主动关闭会话连接: sessionId={}", sessionId);
            }
        }
    }

    /**
     * 解绑 Channel 的所有关联关系（用户映射 + 会话映射）。
     *
     * 核心设计 ——"先验证再删除"模式防止误删：
     * 在移除 userChannelMap 之前，先验证当前存储的 Channel 是否确实是正在解绑的 Channel。
     * 这样做的原因是：用户在极短时间内断线重连时，旧 Channel 的 unbind() 回调可能
     * 在新 Channel 的 bind() 之后才到达。如果不做 identity check，旧 unbind 就会
     * 错误地把新绑定的 Channel 从映射中删除，导致在线用户"凭空消失"。
     *
     * 使用 {@code synchronized} 与 bind() 共用同一把锁，确保 bind/unbind 的原子性。
     */
    public synchronized void unbind(Channel channel) {
        String channelId = channel.id().asLongText();

        // 清理会话映射
        Long sessionId = channelSessionMap.remove(channelId);
        if (sessionId != null) {
            Channel sessionChannel = sessionChannelMap.get(sessionId);
            if (sessionChannel != null && sessionChannel.id().asLongText().equals(channelId)) {
                sessionChannelMap.remove(sessionId);
            }
        }

        // 先从 channelUserMap 移除
        Long userId = channelUserMap.remove(channelId);

        if (userId != null) {
            // 关键：只有当当前绑定的 Channel 确实是正在解绑的 Channel 时才移除
            // 这样可以防止快速重连时误删新绑定的关系
            Channel currentChannel = userChannelMap.get(userId);
            if (currentChannel != null && currentChannel.id().asLongText().equals(channelId)) {
                userChannelMap.remove(userId);
                log.info("用户下线: userId={}, 当前在线人数={}", userId, userChannelMap.size());
                eventPublisher.publishEvent(new UserOfflineEvent(this, userId));
            } else {
                log.debug("用户 {} 已绑定新 Channel，跳过旧 Channel 的解绑", userId);
            }
        }

        channelGroup.remove(channel);
    }

    public Channel getChannel(Long userId) {
        return userChannelMap.get(userId);
    }

    public Long getUserId(Channel channel) {
        return channelUserMap.get(channel.id().asLongText());
    }

    public ChannelGroup getChannelGroup() {
        return channelGroup;
    }

    /**
     * 判断用户是否在线。
     * 同时检查 Channel 存在性和 isActive()，因为 Netty Channel 可能处于半关闭状态
     * （TCP 连接已断开但 Channel 对象尚未被 GC），仅靠 Map.containsKey 不可靠。
     */
    public boolean isOnline(Long userId) {
        Channel channel = userChannelMap.get(userId);
        return channel != null && channel.isActive();
    }

    /** 判断指定会话 ID 是否有活跃的 WebSocket 连接 */
    public boolean isSessionOnline(Long sessionId) {
        Channel channel = sessionChannelMap.get(sessionId);
        return channel != null && channel.isActive();
    }
}
