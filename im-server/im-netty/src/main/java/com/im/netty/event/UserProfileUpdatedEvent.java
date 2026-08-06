package com.im.netty.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 用户编辑资料后发布的事件，由 im-service 层监听并广播给在线好友。
 */
@Getter
public class UserProfileUpdatedEvent extends ApplicationEvent {
    private final Long userId;
    private final String nickname;
    private final String avatar;

    public UserProfileUpdatedEvent(Object source, Long userId, String nickname, String avatar) {
        super(source);
        this.userId = userId;
        this.nickname = nickname;
        this.avatar = avatar;
    }
}
