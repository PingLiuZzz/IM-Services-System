package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * IM 消息实体 —— 系统的核心消息模型，承载所有聊天消息的持久化。
 *
 * <p>设计决策：
 * <ul>
 *   <li>使用 receiverId 统一承载私聊和群聊的目标标识：
 *       私聊时 receiverId = 对话对方的 userId；
 *       群聊时 receiverId = 群 roomId。
 *       这样做的好处是统一消息路由逻辑，减少分支判断。</li>
 *   <li>chatType 区分会话类型（0=私聊, 1=群聊），配合 receiverId 让消息分发路由精准定位目标。</li>
 *   <li>msgType 支持多种消息格式（文本、图片、文件、语音、视频），方便前端根据不同类型
 *       渲染不同的聊天气泡样式。</li>
 *   <li>msgId 由客户端生成（UUID），用于消息去重、撤回、转发等操作。
 *       服务端主键 id 是数据库自有的，两者独立存在的理由是：
 *       客户端需要先知道消息 ID 才能做乐观更新（如"消息发送中→已送达→已读"的状态流转），
 *       不能等入库后才拿到 ID。</li>
 *   <li>replyToSnapshot 不持久化到数据库，而是查询时实时组装，避免引用消息被删除或修改
 *       后快照不一致的问题，同时保证跨分页的引用一致性。</li>
 *   <li>逻辑删除（isDelete）而非物理删除：消息是用户数据资产的一部分，
 *       软删除保留数据完整性，支持后续的数据恢复和法律合规需求。</li>
 * </ul>
 *
 * @author im-service
 */
@Data
@TableName("im_message")
public class ImMessage {

    /** 数据库主键 ID，雪花算法生成，用于分页查询和历史消息翻页 */
    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 发送者用户 ID */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long senderId;

    /**
     * 接收目标 ID：
     * 当 chatType=0（私聊）时，值为对方的 userId；
     * 当 chatType=1（群聊）时，值为群 roomId。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long receiverId;

    /**
     * 会话类型：0 = 私聊（单聊），1 = 群聊。
     * 与 receiverId 配合决定消息的路由目标。
     */
    private Integer chatType;

    /** 消息正文内容，文本消息直接存储，非文本消息存储描述文本（如"[图片]"） */
    private String content;

    /**
     * 消息类型：0 = 文本，1 = 图片，2 = 文件，3 = 语音，4 = 视频，5 = 系统消息。
     * 前端根据此字段选择不同的气泡渲染组件。
     */
    private Integer msgType;

    /**
     * 消息状态：0 = 发送成功/已入库，1 = 已送达（接收方在线），2 = 已读。
     * 注意：状态 3 被特殊用于表示"已撤回"，通过撤回操作覆盖原内容为"[消息已撤回]"并设置状态 3。
     */
    private Integer status;

    /** 客户端生成的消息唯一标识，用于撤回等功能按客户端 ID 查找 */
    private String msgId;

    /** 回复引用：被引用消息的 ID */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long replyTo;

    /** 消息创建时间 */
    private LocalDateTime createdAt;

    /** 最后编辑时间，null 表示未编辑过 */
    private LocalDateTime editedAt;

    /**
     * 是否为转发消息: 0 = 否，1 = 是。
     * 转发消息会保留原消息内容和发送者信息，但 senderId 是转发者本人。
     */
    private Integer forwarded;

    /** 原消息发送者昵称，仅转发消息时有值，用于前端展示"转发自 xxx" */
    private String forwardFrom;

    /**
     * 回复引用的快照：被引用消息的发送者 ID、显示名称和预览文本。
     * 不持久化到数据库，仅在响应历史消息/转发实时消息时填充，避免前端因分页边界导致引用块消失。
     * 结构：{ senderId: Long, senderName: String, text: String }
     */
    @TableField(exist = false)
    private Map<String, Object> replyToSnapshot;

    /** 逻辑删除标记: 0 = 正常，1 = 已删除（用户删除消息后仍保留数据库记录，防止法律合规风险） */
    @TableLogic(value = "0", delval = "1")
    private Integer isDelete;
}
