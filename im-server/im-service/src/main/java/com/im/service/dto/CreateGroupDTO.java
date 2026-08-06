package com.im.service.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
public class CreateGroupDTO {

    @NotBlank(message = "群名称不能为空")
    private String name;

    private List<Long> memberIds;
    private String avatar;
}
