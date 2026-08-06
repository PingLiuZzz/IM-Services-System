package com.im.netty.event;

import org.springframework.context.ApplicationEvent;

import java.util.Map;

/**
 * 转发消息事件 — MessageServiceImpl 插入转发消息后发布，
 * 由 im-netty 层监听并广播到目标会话。
 */
public class ForwardMessageEvent extends ApplicationEvent {

    private final Map<String, Object> messageData;

    public ForwardMessageEvent(Object source, Map<String, Object> messageData) {
        super(source);
        this.messageData = messageData;
    }

    public Map<String, Object> getMessageData() {
        return messageData;
    }
}
