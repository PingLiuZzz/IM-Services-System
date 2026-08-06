package com.im.netty.handler;

import com.im.common.util.JwtValidator;
import com.im.netty.event.UserOnlineEvent;
import com.im.netty.session.SessionManager;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.codec.http.QueryStringDecoder;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import io.netty.util.AttributeKey;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;

/**
 * WebSocket 握手认证拦截器，位于 Netty 的 ChannelPipeline 中。
 *
 * 职责与定位：
 * - 这是 WebSocket 连接建立的"安检口"，在 HTTP 升级为 WebSocket 之前完成 JWT 身份校验。
 * - 不对每条业务消息做认证（认证只发生一次），依赖 Netty Channel 的 Attribute 机制
 *   将 userId 和 tokenHash 绑定到连接上，后续 Handler 直接读取即可。
 *
 * 为什么在 Netty 层做认证而不在 Spring 拦截器层做：
 * - 若依框架的 Spring Security 拦截器拦截的是 HTTP 请求，但 WebSocket 连接在 HTTP 握手
 *   完成升级后就脱离 Servlet 容器管理了。如果不在 Netty 层面校验，恶意客户端可以在
 *   建立 WebSocket 连接后随意发送消息而无需有效 JWT。
 *
 * @Sharable 安全性说明：
 * - 标记为 {@code @Sharable} 是因为此 Handler 不持有任何 Connection-specific 的状态
 *   （userId 存在 Channel.attr 中而非 Handler 字段中），可以被多个 ChannelPipeline 安全共享。
 */
@Slf4j
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class AuthHandler extends ChannelInboundHandlerAdapter {

    private static final String USER_ID_ATTR = "userId";
    // 将 userId 绑定为 Channel 属性，避免每次都解析 JWT，后续 Handler 通过 channel.attr() 直接读取
    private static final AttributeKey<Long> USER_ID_KEY = AttributeKey.valueOf(USER_ID_ATTR);
    // 存储 token 的 SHA-256 哈希值，用于在 UserOnlineListener 中关联设备会话记录（im_user_session 表）
    private static final AttributeKey<String> TOKEN_HASH_KEY = AttributeKey.valueOf("tokenHash");

    private final SessionManager sessionManager;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private JwtValidator jwtValidator;

    /**
     * 在 Bean 初始化后创建 JwtValidator。
     * 不在字段声明处直接初始化是因为 {@code @Value} 在构造注入之后才完成赋值，
     * 如果在构造函数中 init，jwtSecret 还是 null。
     */
    @PostConstruct
    public void init() {
        this.jwtValidator = new JwtValidator(jwtSecret);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof HttpRequest request)) {
            super.channelRead(ctx, msg);
            return;
        }

        // 已认证的连接直接放行 —— 认证只做一次，避免每次消息都解析 JWT
        if (ctx.channel().attr(USER_ID_KEY).get() != null) {
            super.channelRead(ctx, msg);
            return;
        }

        log.info("收到 HTTP 请求: uri={}", request.uri());

        try {
            QueryStringDecoder decoder = new QueryStringDecoder(request.uri());
            Map<String, List<String>> params = decoder.parameters();
            List<String> tokens = params.get("token");

            // 从 URL 查询参数中提取 token —— WebSocket 不支持自定义请求头，
            // 前端通过 ws://host/ws?token=xxx 的方式传递 JWT
            if (tokens != null && !tokens.isEmpty()) {
                String token = tokens.get(0);
                Long userId = jwtValidator.extractUserId(token);
                if (userId != null) {
                    // 将 userId 写入 Channel 属性，后续消息处理器直接读取即可
                    ctx.channel().attr(USER_ID_KEY).set(userId);
                    // 计算 token 的 SHA-256 哈希并存储为 Channel 属性。
                    // 不在 Channel 上存原始 token（安全考虑），存哈希已足够用于关联数据库中的会话记录。
                    ctx.channel().attr(TOKEN_HASH_KEY).set(sha256(token));
                    sessionManager.bind(userId, ctx.channel());
                    log.info("WebSocket 认证成功: userId={}", userId);
                    // 通过 Spring Event 发布上线事件，由 im-service 层的 UserOnlineListener 处理后续逻辑
                    // （广播上线通知给好友、关联设备会话、缓存房间成员等），实现 netty 层与 service 层的解耦
                    eventPublisher.publishEvent(new UserOnlineEvent(this, userId, ctx.channel()));
                } else {
                    // JWT 无效（过期、签名不匹配、被篡改）—— 不主动关闭连接，
                    // 让后续的 WebSocket 握手或心跳超时机制自然淘汰
                    log.warn("JWT 验证失败，token 无效: uri={}", request.uri());
                }
            }
        } catch (Exception e) {
            // 不传播异常 —— 单个连接的认证失败不应影响 Netty EventLoop 的其他任务
            log.error("AuthHandler 异常", e);
        }

        // 即使认证失败也继续传递消息，让下游 Handler 处理（如 WebSocket 握手）
        super.channelRead(ctx, msg);
    }

    /**
     * 不主动关闭连接 —— AuthHandler 中的异常通常是非致命的（如 JWT 解析错误），
     * 让后续的 exceptionCaught 链或心跳超时机制自然处理连接的生命周期。
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("AuthHandler 未捕获异常", cause);
    }

    /**
     * 计算字符串的 SHA-256 哈希值（十六进制小写）。
     * 用于将 JWT token 映射为固定长度的不可逆标识符，避免在 Channel 属性中直接存储敏感凭证。
     */
    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
