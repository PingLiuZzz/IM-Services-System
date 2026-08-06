package com.im.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum MessageStatus {
    SENT(0, "已发送"),
    DELIVERED(1, "已送达"),
    READ(2, "已读");

    private final int code;
    private final String description;
}