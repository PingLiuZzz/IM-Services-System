package com.im.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum MessageType {
    CHAT("CHAT", "聊天消息"),
    ACK("ACK", "消息回执"),
    SYSTEM("SYSTEM", "系统通知"),
    HEARTBEAT("HEARTBEAT", "心跳"),
    SYNC("SYNC", "离线消息同步"),
    FRIEND_REQUEST("FRIEND_REQUEST", "好友请求通知"),
    FRIEND_ACCEPTED("FRIEND_ACCEPTED", "好友请求已同意"),
    GROUP_NOTIFY("GROUP_NOTIFY", "群组变动通知");

    private final String code;
    private final String description;

    public static MessageType fromCode(String code) {
        for (MessageType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("未知消息类型: " + code);
    }
}