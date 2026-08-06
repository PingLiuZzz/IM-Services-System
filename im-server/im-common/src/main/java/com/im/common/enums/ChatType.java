package com.im.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ChatType {
    PRIVATE(0, "单聊"),
    GROUP(1, "群聊");

    private final int code;
    private final String description;
}