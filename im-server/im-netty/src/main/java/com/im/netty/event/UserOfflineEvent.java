package com.im.netty.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class UserOfflineEvent extends ApplicationEvent {
    private final Long userId;

    public UserOfflineEvent(Object source, Long userId) {
        super(source);
        this.userId = userId;
    }
}
