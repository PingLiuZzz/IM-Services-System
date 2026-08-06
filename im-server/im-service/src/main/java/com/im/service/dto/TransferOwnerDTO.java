package com.im.service.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TransferOwnerDTO {

    @NotNull(message = "新群主ID不能为空")
    private Long newOwnerId;
}
