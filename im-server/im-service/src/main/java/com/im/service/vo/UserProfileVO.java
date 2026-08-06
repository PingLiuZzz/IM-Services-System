package com.im.service.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;
    private String username;
    private String nickname;
    private String avatar;
    private String bio;
    private String phone;
    private Boolean online;
    private String lastSeenAt;
    private Integer commonGroupCount;
    private Boolean isFriend;
    private Boolean canAddFriend;
    private Boolean canSendMessage;
    private Integer friendRequestStatus;
    private String email;
    private Integer gender;
    private String birthday;
}
