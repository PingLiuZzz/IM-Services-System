package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

@Data
@TableName("im_group_permission")
public class ImGroupPermission {
    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;
    private Integer role;
    private Integer sendMedia;
    private Integer sendSticker;
    private Integer mentionAll;
    private Integer pinMessage;
    private Integer changeInfo;
    private Integer inviteUser;
    private Integer kickUser;
    private Integer muteUser;
}
