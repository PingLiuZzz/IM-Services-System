package com.im.service.dto;

import lombok.Data;

@Data
public class GroupPermissionDTO {
    private Integer role;
    private Integer sendMedia;
    private Integer sendSticker;
    private Integer mentionAll;
    private Integer pinMessage;
    private Integer changeInfo;
    private Integer inviteUser;
    private Integer kickUser;
    private Integer muteUser;
}
