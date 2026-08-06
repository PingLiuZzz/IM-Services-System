package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 聊天室/会话实体 —— 统一承载私聊和群聊两种会话模型。
 *
 * <p>设计决策：
 * <ul>
 *   <li>使用 roomType 区分私聊房间（0）和群聊房间（1），
 *       私聊房间的 name 格式固定为 "private_minId_maxId"（两个用户 ID 排序后拼接），
 *       确保同一对用户只会创建一个私聊房间，避免了"A→B"和"B→A"两条记录的冗余。</li>
 *   <li>群聊的 creatorId 记录创建者，用于群主权限判断（如解散群、设置管理员）。</li>
 *   <li>memberCount 是冗余字段，避免每次展示群列表时都要 JOIN 成员表统计人数。
 *       代价是需要在加减成员时同步更新此字段。</li>
 *   <li>maxMembers 限制群成员上限，普通群和超级群有不同的默认上限。</li>
 *   <li>pinnedMsgId / pinnedBy / pinnedAt 实现群聊消息置顶功能，一个群同时只能置顶一条消息。</li>
 *   <li>slowMode 实现慢速模式：成员在指定秒数内只能发送一条消息，用于控制群内消息刷屏。</li>
 *   <li>joinApproval 控制加群是否需要群主/管理员审批，默认需要审批以防止垃圾用户入群。</li>
 *   <li>historyVisible 控制新成员是否能看到入群前的历史消息，保护群内历史讨论的隐私。</li>
 *   <li>lastMessage / lastMessageTime / friendName 均为非数据库字段，在查询时通过关联查询填充，
 *       用于会话列表页展示，避免每次加载会话列表都执行昂贵的 JOIN 操作。</li>
 * </ul>
 *
 * @author im-service
 */
@Data
@TableName("im_chat_room")
public class ImChatRoom {

    /** 房间唯一标识 */
    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 房间名称：
     * 私聊时格式为 "private_minId_maxId"（两用户 ID 排序后拼接，确保唯一性）；
     * 群聊时为用户自定义的群名称。
     */
    private String name;

    /**
     * 房间类型：0 = 私聊（一对一对话），1 = 群聊。
     * 此字段决定消息路由规则和 UI 展示方式。
     */
    private Integer roomType;

    /** 创建者用户 ID，群主拥有最高管理权限 */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long creatorId;

    /**
     * 当前成员数量（冗余字段）。
     * 为避免每次展示群列表都 COUNT 成员表，将此值冗余存储在房间记录中。
     * 成员加入/退出时需同步更新此值。
     */
    private Integer memberCount;

    /** 群头像 URL，为空时前端展示默认群头像 */
    private String avatar;

    /**
     * 群成员上限。
     * 普通群（groupType=0）默认 200 人，超级群（groupType=1）默认 2000 人。
     */
    private Integer maxMembers;

    /** 群公告内容，群主/管理员可编辑 */
    private String announcement;

    /**
     * 房间状态：0 = 已解散/已删除，1 = 正常。
     * 解散后的房间不允许发送新消息，但历史消息仍可查看。
     */
    private Integer status;

    /** 房间创建时间 */
    private LocalDateTime createdAt;

    /** 置顶消息ID */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long pinnedMsgId;

    /** 置顶操作者ID */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long pinnedBy;

    /** 置顶时间 */
    private LocalDateTime pinnedAt;

    /** 群类型: 0 = 普通群（上限 200 人），1 = 超级群（上限 2000 人，支持更多管理功能） */
    private Integer groupType;

    /** 是否公开群: 0 = 否（不显示在群搜索中），1 = 是（可通过群搜索找到并加入） */
    private Integer isPublic;

    /**
     * 邀请链接的唯一 token。
     * 通过此链接加入群组时，如果 joinApproval=0 则直接加入，否则需审批。
     */
    private String joinLink;

    /**
     * 慢速模式间隔（秒），0 表示关闭慢速模式。
     * 开启后成员在此时间间隔内只能发送一条消息，有效防止刷屏。
     */
    private Integer slowMode;

    /** 加群是否需审批: 0 = 不需要（直接加入），1 = 需要（等待群主/管理员审批） */
    private Integer joinApproval;

    /** 新成员是否可见历史消息: 0 = 否（入群后只能看到入群后的消息），1 = 是（可见全部历史消息） */
    private Integer historyVisible;

    /** 非数据库字段：最后一条消息内容，在会话列表查询时填充 */
    @TableField(exist = false)
    private String lastMessage;

    /** 非数据库字段：最后一条消息时间，在会话列表查询时填充 */
    @TableField(exist = false)
    private LocalDateTime lastMessageTime;

    /** 非数据库字段：私聊房间中对方的昵称，用于会话列表展示 */
    @TableField(exist = false)
    private String friendName;

    /** 非数据库字段：当前用户在该房间的未读消息数，查询时填充 */
    @TableField(exist = false)
    private Integer unreadCount;
}
