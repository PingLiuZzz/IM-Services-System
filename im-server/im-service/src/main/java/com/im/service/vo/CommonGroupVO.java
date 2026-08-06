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
public class CommonGroupVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String name;
    private String avatar;
    private Integer memberCount;
}
