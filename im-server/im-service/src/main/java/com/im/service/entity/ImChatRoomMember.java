package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_chat_room_member")
public class ImChatRoomMember {

    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;
    /** 角色：0=普通成员，1=管理员，2=群主 */
    private Integer role;
    /** 状态：0=正常，1=禁言 */
    private Integer status;
    /** 是否已归档：0=正常，1=已归档 */
    private Integer hidden;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long lastReadMsgId;
    private LocalDateTime joinedAt;
}
