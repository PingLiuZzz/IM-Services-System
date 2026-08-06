package com.im.netty.event;

import com.im.common.protocol.WSMessage;
import org.springframework.context.ApplicationEvent;

public class NettyMessageEvent extends ApplicationEvent {

    private final WSMessage message;
    private final Long senderId;

    public NettyMessageEvent(Object source, WSMessage message, Long senderId) {
        super(source);
        this.message = message;
        this.senderId = senderId;
    }

    public WSMessage getMessage() {
        return message;
    }

    public Long getSenderId() {
        return senderId;
    }
}
