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
public class FriendVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long friendId;
    private String nickname;
    private String avatar;
    private String remark;
    private Boolean online;
    private String bio;
    private String lastSeenAt;
}
