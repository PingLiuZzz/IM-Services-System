package com.im.netty.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.im.common.protocol.WSMessage;
import com.im.netty.session.SessionManager;
import io.netty.channel.Channel;
import io.netty.channel.group.ChannelGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 监听转发消息事件，将转发的消息通过 WebSocket 广播到目标会话。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ForwardMessageEventListener {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new SimpleModule()
                    .addSerializer(Long.class, ToStringSerializer.instance)
                    .addSerializer(Long.TYPE, ToStringSerializer.instance));

    private final SessionManager sessionManager;
    private final StringRedisTemplate redisTemplate;

    @Async
    @EventListener
    public void handleForwardMessage(ForwardMessageEvent event) {
        try {
            Map<String, Object> data = event.getMessageData();
            WSMessage wsMsg = WSMessage.chat(data);

            Long senderId = toLong(data.get("senderId"));
            Long receiverId = toLong(data.get("receiverId"));
            int chatType = toInt(data.get("chatType"));

            if (chatType == 1) {
                broadcastToRoom(wsMsg, senderId, receiverId);
            } else {
                sendToUser(receiverId, wsMsg);
            }

            // 同时推送给发送方，使其会话列表实时更新（前端会过滤自收消息的未读递增）
            sendToUser(senderId, wsMsg);

            log.info("转发消息已广播: senderId={}, receiverId={}, chatType={}", senderId, receiverId, chatType);
        } catch (Exception e) {
            log.error("转发消息广播失败", e);
        }
    }

    private void broadcastToRoom(WSMessage msg, Long senderId, Long roomId) {
        String roomKey = "im:room:members:" + roomId;
        ChannelGroup allChannels = sessionManager.getChannelGroup();
        int successCount = 0;

        for (Channel ch : allChannels) {
            Long targetUserId = sessionManager.getUserId(ch);
            if (senderId.equals(targetUserId)) continue;
            if (targetUserId == null || !ch.isActive()) continue;
            Boolean isMember = redisTemplate.opsForSet().isMember(roomKey, String.valueOf(targetUserId));
            if (!Boolean.TRUE.equals(isMember)) continue;

            ch.writeAndFlush(msg).addListener(future -> {
                if (!future.isSuccess()) {
                    log.error("转发消息写入失败: targetUserId={}", targetUserId, future.cause());
                }
            });
            successCount++;
        }
        log.info("转发消息群播完成: roomId={}, 发送数={}", roomId, successCount);
    }

    private void sendToUser(Long userId, WSMessage msg) {
        Channel channel = sessionManager.getChannel(userId);
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(msg);
        } else {
            try {
                String json = MAPPER.writeValueAsString(msg);
                redisTemplate.opsForList().rightPush("im:offline:" + userId, json);
            } catch (Exception e) {
                log.error("转发离线消息存储失败: userId={}", userId, e);
            }
        }
    }

    private static Long toLong(Object val) {
        if (val instanceof Number num) return num.longValue();
        return Long.parseLong(val.toString());
    }

    private static int toInt(Object val) {
        if (val instanceof Number num) return num.intValue();
        return Integer.parseInt(val.toString());
    }
}
