package com.im.service.dto;

import lombok.Data;

@Data
public class PrivacyDTO {
    private Integer whoCanAddMe;
    private Integer whoCanSeePhone;
    private Integer whoCanSeeLastSeen;
}
