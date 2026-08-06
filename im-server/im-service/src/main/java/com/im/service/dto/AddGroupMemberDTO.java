package com.im.service.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AddGroupMemberDTO {

    @NotNull(message = "用户ID不能为空")
    private Long userId;
}
