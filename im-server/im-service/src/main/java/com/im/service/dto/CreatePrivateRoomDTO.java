package com.im.service.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreatePrivateRoomDTO {

    @NotNull(message = "好友ID不能为空")
    private Long friendId;
}
