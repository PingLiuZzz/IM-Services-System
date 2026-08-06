package com.im.service.dto;

import lombok.Data;

@Data
public class NotifySettingDTO {
    private Integer notifySound;
    private Integer notifyPreview;
    private Integer notifyDesktop;
    private Integer notifyCall;
}
