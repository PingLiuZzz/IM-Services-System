package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 好友关系实体 —— 记录用户之间的双向好友关系。
 *
 * <p>设计决策：
 * <ul>
 *   <li>采用单向存储（只存一条记录表示 userId 和 friendId 是好友），而非双向存两条。
 *       这样做的理由是减少存储空间、避免双向数据不一致（如一方删除好友另一方未删）。
 *       查询某用户的所有好友时，只需查询 userId 或 friendId 等于该用户 ID 的所有记录。</li>
 *   <li>添加好友需要经过"发送申请 → 对方同意"的流程，
 *       这点与 QQ/微信的设计一致：好友关系不是单向关注，而是双向确认。</li>
 *   <li>好友关系建立后才允许查看对方的手机号和最后在线时间（取决于隐私设置）。
 *       因此本实体与 ImUser 的隐私字段（whoCanSeePhone / whoCanSeeLastSeen）有密切关联。</li>
 *   <li>remark 字段存储的是 userId 给 friendId 设置的备注名，
 *       用于好友列表展示时替代对方的原始昵称。</li>
 * </ul>
 *
 * @author im-service
 */
@Data
@TableName("im_friend")
public class ImFriend {

    /** 关系唯一标识 */
    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 用户 ID（关系的一端） */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;

    /** 好友的用户 ID（关系的另一端） */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long friendId;

    /**
     * 备注名：当前用户给好友设置的显示名称。
     * 非空时前端聊天界面和好友列表优先展示此名称，而非对方的原始昵称。
     */
    private String remark;

    /** 好友关系建立时间 */
    private LocalDateTime createdAt;
}
