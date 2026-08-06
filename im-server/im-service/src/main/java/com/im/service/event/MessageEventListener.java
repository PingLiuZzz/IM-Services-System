package com.im.service.event;

import com.im.netty.event.NettyMessageEvent;
import com.im.service.entity.ImChatRoom;
import com.im.service.entity.ImMessage;
import com.im.service.service.IChatRoomService;
import com.im.service.service.IMessageService;
import com.im.service.util.ParamUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class MessageEventListener {

    private final IMessageService messageService;
    private final IChatRoomService chatRoomService;

    @Async
    @EventListener
    public void handleNettyMessage(NettyMessageEvent event) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) event.getMessage().getData();

            ImMessage message = new ImMessage();
            message.setSenderId(event.getSenderId());
            message.setReceiverId(ParamUtil.getLong(data, "receiverId"));
            message.setChatType(ParamUtil.getInt(data, "chatType"));
            message.setContent((String) data.get("content"));
            message.setMsgType(data.get("msgType") != null ? ParamUtil.getInt(data, "msgType") : 0);
            // 保存客户端 msgId，撤回时按此字段查找
            Object clientMsgId = data.get("msgId");
            if (clientMsgId != null) {
                message.setMsgId(clientMsgId.toString());
            }

            // 保存回复引用字段
            Object replyTo = data.get("replyTo");
            if (replyTo != null) {
                try {
                    message.setReplyTo(Long.parseLong(replyTo.toString()));
                } catch (NumberFormatException ignored) {
                }
            }

            // 私聊消息的 receiverId 是目标用户 ID，需要解析为 roomId 以统一查询历史消息
            int chatType = message.getChatType();
            if (chatType == 0) {
                ImChatRoom privateRoom = chatRoomService.getOrCreatePrivateRoom(
                        message.getSenderId(), message.getReceiverId());
                message.setReceiverId(privateRoom.getId());
            }

            Object ts = data.get("timestamp");
            if (ts instanceof Number num) {
                message.setCreatedAt(LocalDateTime.ofInstant(Instant.ofEpochMilli(num.longValue()), ZoneId.systemDefault()));
            } else {
                message.setCreatedAt(LocalDateTime.now());
            }

            messageService.saveMessage(message);
            log.info("消息已持久化: id={}, senderId={}, receiverId={}, chatType={}",
                    message.getId(), message.getSenderId(), message.getReceiverId(), chatType);
        } catch (Exception e) {
            log.error("消息持久化失败", e);
        }
    }
}
