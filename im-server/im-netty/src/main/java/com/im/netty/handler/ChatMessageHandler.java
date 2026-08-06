package com.im.netty.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.im.common.protocol.WSMessage;
import com.im.netty.event.NettyMessageEvent;
import com.im.netty.session.SessionManager;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.group.ChannelGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class ChatMessageHandler extends SimpleChannelInboundHandler<WSMessage> {

    private static final String USER_ID_ATTR = "userId";
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new SimpleModule()
                    .addSerializer(Long.class, ToStringSerializer.instance)
                    .addSerializer(Long.TYPE, ToStringSerializer.instance));

    private final ApplicationEventPublisher eventPublisher;
    private final SessionManager sessionManager;
    private final StringRedisTemplate redisTemplate;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, WSMessage msg) {
        String type = msg.getType();
        if ("CHAT".equals(type)) {
            handleChat(ctx, msg);
        } else if ("TYPING".equals(type)) {
            handleTyping(ctx, msg);
        } else if ("RECALL".equals(type)) {
            handleRecall(ctx, msg);
        } else if ("MESSAGE_EDIT".equals(type)) {
            handleMessageEdit(ctx, msg);
        } else if ("MESSAGE_PIN".equals(type)) {
            handleMessagePin(ctx, msg);
        } else if (type != null && type.startsWith("CALL_")) {
            handleCallSignal(ctx, msg, type);
        }
    }

    private void handleChat(ChannelHandlerContext ctx, WSMessage msg) {
        Object userIdAttr = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userIdAttr == null) {
            log.warn("未认证的连接发送消息，关闭连接: channelId={}", ctx.channel().id());
            ctx.close();
            return;
        }
        Long senderId = (Long) userIdAttr;
        log.info("收到聊天消息: senderId={}, type={}", senderId, msg.getType());

        // 群聊消息权限校验
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) msg.getData();
        int chatType = data.get("chatType") != null ? toInt(data.get("chatType")) : 0;
        if (chatType == 1) {
            Object receiverIdObj = data.get("receiverId");
            if (receiverIdObj == null) {
                log.warn("群聊消息缺少 receiverId，拒绝发送: senderId={}", senderId);
                sendErrorAck(ctx, data, "消息发送失败：缺少房间ID");
                return;
            }
            Long roomId = toLong(receiverIdObj);
            String roomKey = "im:room:members:" + roomId;

            // 校验成员身份（Redis 缓存未命中时放行，避免 Redis 重启后群聊不可用）
            Boolean isMember = redisTemplate.opsForSet().isMember(roomKey, String.valueOf(senderId));
            if (isMember == null) {
                log.info("成员缓存未命中，放行消息: senderId={}, roomId={}", senderId, roomId);
            } else if (!isMember) {
                log.warn("非群成员发送消息被拒绝: senderId={}, roomId={}", senderId, roomId);
                sendErrorAck(ctx, data, "你不在该群聊中，无法发送消息");
                return;
            }

            // 校验禁言状态（缓存未命中时不拒绝）
            String mutedKey = "im:room:muted:" + roomId;
            Boolean isMuted = redisTemplate.opsForSet().isMember(mutedKey, String.valueOf(senderId));
            if (Boolean.TRUE.equals(isMuted)) {
                log.warn("被禁言用户发送消息被拒绝: senderId={}, roomId={}", senderId, roomId);
                sendErrorAck(ctx, data, "你已被管理员禁言，无法发送消息");
                return;
            }
        }

        try {
            // 先发布持久化事件，只有持久化成功才路由消息
            eventPublisher.publishEvent(new NettyMessageEvent(this, msg, senderId));
            // 持久化成功后路由消息给接收方
            routeMessage(msg, senderId);

            Object msgIdObj = data.get("msgId");
            if (msgIdObj != null) {
                WSMessage ackMsg = WSMessage.ack(msgIdObj.toString(), 1);
                ctx.channel().writeAndFlush(ackMsg);
            }
        } catch (Exception e) {
            log.error("消息持久化失败，消息将不会被路由: senderId={}", senderId, e);
            // 通知发送方消息发送失败，请重试
            sendErrorAck(ctx, data, "消息发送失败，请重试");
        }
    }

    /** 发送错误 ACK 通知客户端消息被拒绝 */
    private void sendErrorAck(ChannelHandlerContext ctx, Map<String, Object> data, String reason) {
        Object msgIdObj = data.get("msgId");
        if (msgIdObj != null) {
            WSMessage ackMsg = WSMessage.ack(msgIdObj.toString(), 0);
            ctx.channel().writeAndFlush(ackMsg);
        }
        WSMessage errorMsg = WSMessage.builder()
                .type("SYSTEM")
                .data(Map.of("content", reason))
                .timestamp(System.currentTimeMillis())
                .build();
        ctx.channel().writeAndFlush(errorMsg);
    }

    private void handleTyping(ChannelHandlerContext ctx, WSMessage msg) {
        Object userIdAttr = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userIdAttr == null) return;
        Long senderId = (Long) userIdAttr;

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) msg.getData();
        Object receiverIdObj = data.get("receiverId");
        if (receiverIdObj == null) return;
        Long receiverId = toLong(receiverIdObj);
        int chatType = data.get("chatType") != null ? toInt(data.get("chatType")) : 0;

        Map<String, Object> forwardData = new java.util.HashMap<>(data);
        forwardData.put("senderId", senderId);
        WSMessage forwardMsg = WSMessage.typing(forwardData);

        if (chatType == 1) {
            broadcastToRoom(forwardMsg, senderId, receiverId);
        } else {
            sendToUser(receiverId, forwardMsg);
        }
    }

    private void handleRecall(ChannelHandlerContext ctx, WSMessage msg) {
        Object userIdAttr = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userIdAttr == null) return;
        Long senderId = (Long) userIdAttr;

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) msg.getData();
        Object msgIdObj = data.get("msgId");
        if (msgIdObj == null) return;

        int chatType = data.get("chatType") != null ? toInt(data.get("chatType")) : 0;
        Object receiverIdObj = data.get("receiverId");
        if (receiverIdObj == null) return;
        Long receiverId = toLong(receiverIdObj);

        Map<String, Object> recallData = new java.util.HashMap<>(data);
        recallData.put("senderId", senderId);
        WSMessage recallMsg = WSMessage.recall(recallData);

        if (chatType == 1) {
            broadcastToRoom(recallMsg, senderId, receiverId);
        } else {
            sendToUser(receiverId, recallMsg);
        }
    }

    private void handleMessageEdit(ChannelHandlerContext ctx, WSMessage msg) {
        Object userIdAttr = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userIdAttr == null) return;
        Long senderId = (Long) userIdAttr;

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) msg.getData();
        int chatType = data.get("chatType") != null ? toInt(data.get("chatType")) : 0;
        Object receiverIdObj = data.get("receiverId");
        if (receiverIdObj == null) return;
        Long receiverId = toLong(receiverIdObj);

        Map<String, Object> editData = new java.util.HashMap<>(data);
        editData.put("senderId", senderId);
        WSMessage editMsg = WSMessage.messageEdit(editData);

        if (chatType == 1) {
            broadcastToRoom(editMsg, senderId, receiverId);
        } else {
            sendToUser(receiverId, editMsg);
        }
    }

    private void handleMessagePin(ChannelHandlerContext ctx, WSMessage msg) {
        Object userIdAttr = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userIdAttr == null) return;
        Long senderId = (Long) userIdAttr;

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) msg.getData();
        Object receiverIdObj = data.get("roomId");
        if (receiverIdObj == null) return;
        Long roomId = toLong(receiverIdObj);

        Map<String, Object> pinData = new java.util.HashMap<>(data);
        pinData.put("operatorId", senderId);
        WSMessage pinMsg = WSMessage.messagePin(pinData);
        broadcastToRoom(pinMsg, senderId, roomId);
    }

    private void handleCallSignal(ChannelHandlerContext ctx, WSMessage msg, String type) {
        Object userIdAttr = ctx.channel().attr(io.netty.util.AttributeKey.valueOf(USER_ID_ATTR)).get();
        if (userIdAttr == null) return;
        Long senderId = (Long) userIdAttr;

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) msg.getData();
        Object targetIdObj = data.get("targetId");
        if (targetIdObj == null) return;
        Long targetId = toLong(targetIdObj);

        // 在信令数据中补充发送者信息
        Map<String, Object> forwardData = new java.util.HashMap<>(data);
        forwardData.put("fromUserId", senderId);

        WSMessage forwardMsg = WSMessage.builder()
                .type(type)
                .data(forwardData)
                .timestamp(System.currentTimeMillis())
                .build();

        sendToUser(targetId, forwardMsg);
        log.info("通话信令转发: type={}, from={}, to={}", type, senderId, targetId);
    }

    private void routeMessage(WSMessage msg, Long senderId) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) msg.getData();
            // 注入服务端已认证的 senderId，覆盖客户端传入值
            data.put("senderId", senderId);
            Object receiverIdObj = data.get("receiverId");
            if (receiverIdObj == null) {
                log.warn("消息缺少 receiverId，跳过路由");
                return;
            }
            Long receiverId = toLong(receiverIdObj);
            Object chatTypeObj = data.get("chatType");
            int chatType = chatTypeObj != null ? toInt(chatTypeObj) : 1;

            log.info("消息路由: senderId={}, receiverId={}, chatType={}, ChannelGroup大小={}",
                    senderId, receiverId, chatType, sessionManager.getChannelGroup().size());

            if (chatType == 1) {
                broadcastToRoom(msg, senderId, receiverId);
            } else {
                sendToUser(receiverId, msg);
            }
        } catch (Exception e) {
            log.error("消息路由失败", e);
        }
    }

    /**
     * 基于 Redis Set 缓存的房间成员进行群播，避免向非成员推送。
     */
    private void broadcastToRoom(WSMessage msg, Long senderId, Long roomId) {
        String roomKey = "im:room:members:" + roomId;
        ChannelGroup allChannels = sessionManager.getChannelGroup();
        int successCount = 0;

        for (Channel ch : allChannels) {
            Long targetUserId = sessionManager.getUserId(ch);
            if (senderId.equals(targetUserId)) {
                continue;
            }
            if (targetUserId == null || !ch.isActive()) {
                continue;
            }
            // 检查目标用户是否为该房间成员
            Boolean isMember = redisTemplate.opsForSet().isMember(roomKey, String.valueOf(targetUserId));
            if (!Boolean.TRUE.equals(isMember)) {
                continue;
            }
            ch.writeAndFlush(msg).addListener(future -> {
                if (!future.isSuccess()) {
                    log.error("消息写入失败: targetUserId={}, channelId={}",
                            targetUserId, ch.id().asShortText(), future.cause());
                }
            });
            successCount++;
        }

        log.info("群播消息: roomId={}, senderId={}, 发送数={}", roomId, senderId, successCount);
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
                log.error("离线消息存储失败: userId={}", userId, e);
            }
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("ChatMessageHandler 异常", cause);
        ctx.close();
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
