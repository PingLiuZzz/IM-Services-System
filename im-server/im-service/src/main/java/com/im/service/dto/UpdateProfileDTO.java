package com.im.service.dto;

import lombok.Data;

@Data
public class UpdateProfileDTO {

    private String nickname;
    private String bio;
    private String avatar;
    private String phone;
    private String email;
    private Integer gender;
    private java.time.LocalDate birthday;
}
