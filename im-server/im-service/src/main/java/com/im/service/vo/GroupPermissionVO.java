package com.im.service.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupPermissionVO {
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
