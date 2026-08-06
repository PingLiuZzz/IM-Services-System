package com.im.netty.event;

import io.netty.channel.Channel;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class UserOnlineEvent extends ApplicationEvent {
    private final Long userId;
    private final Channel channel;

    public UserOnlineEvent(Object source, Long userId, Channel channel) {
        super(source);
        this.userId = userId;
        this.channel = channel;
    }
}
