package com.im.netty.handler;

import com.im.common.protocol.WSMessage;
import com.im.netty.session.SessionManager;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.timeout.IdleStateEvent;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class HeartbeatHandler extends SimpleChannelInboundHandler<WSMessage> {

    private static final String USER_ID_ATTR = "userId";
    private final StringRedisTemplate redisTemplate;
    private final SessionManager sessionManager;

    // 专用线程池，避免使用 ForkJoinPool.commonPool()
    private final ExecutorService redisExecutor = Executors.newFixedThreadPool(2,
            r -> {
                Thread t = new Thread(r, "redis-heartbeat-worker");
                t.setDaemon(true);
                return t;
            });

    @PreDestroy
    public void destroy() {
        redisExecutor.shutdown();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        sessionManager.unbind(ctx.channel());
        Object userId = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userId != null) {
            // 使用专用线程池执行 Redis 操作，避免阻塞 Netty 事件循环
            CompletableFuture.runAsync(() -> {
                try {
                    redisTemplate.delete("im:online:" + userId);
                } catch (Exception e) {
                    log.warn("删除在线状态失败: userId={}", userId, e);
                }
            }, redisExecutor);
            log.info("用户连接断开: userId={}, channelId={}", userId, ctx.channel().id().asShortText());
        }
        super.channelInactive(ctx);
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent) {
            log.warn("连接空闲超时，关闭连接: channelId={}", ctx.channel().id());
            Object userId = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
            if (userId != null) {
                CompletableFuture.runAsync(() -> {
                    try {
                        redisTemplate.delete("im:online:" + userId);
                    } catch (Exception e) {
                        log.warn("删除在线状态失败: userId={}", userId, e);
                    }
                }, redisExecutor);
            }
            ctx.close();
        } else {
            super.userEventTriggered(ctx, evt);
        }
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, WSMessage msg) {
        if ("HEARTBEAT".equals(msg.getType())) {
            Object userId = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
            if (userId != null) {
                CompletableFuture.runAsync(() -> {
                    try {
                        redisTemplate.opsForValue().set("im:online:" + userId, "1");
                    } catch (Exception e) {
                        log.warn("更新在线状态失败: userId={}", userId, e);
                    }
                }, redisExecutor);
            }
            ctx.channel().writeAndFlush(WSMessage.heartbeat());
        } else {
            ctx.fireChannelRead(msg);
        }
    }
}
