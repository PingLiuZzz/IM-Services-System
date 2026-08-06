package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_group_invite_link")
public class ImGroupInviteLink {

    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long creatorId;
    private String token;
    private String name;
    private LocalDateTime expireAt;
    private Integer maxUses;
    private Integer usedCount;
    private Boolean revoked;
    private LocalDateTime createdAt;

    /** 是否已过期（非数据库字段，查询时计算） */
    @TableField(exist = false)
    private Boolean expired;
}
