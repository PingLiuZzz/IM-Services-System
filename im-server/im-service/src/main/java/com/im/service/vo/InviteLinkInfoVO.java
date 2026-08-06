package com.im.service.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 邀请链接详情 VO
 * 用于前端卡片展示：群名称、成员数、链接状态、是否已加入等
 */
@Data
@Builder
public class InviteLinkInfoVO {

    /** 链接 token */
    private String token;

    /** 链接名称 */
    private String name;

    /** 过期时间，null 表示永不过期 */
    private LocalDateTime expireAt;

    /** 是否已过期 */
    private boolean expired;

    /** 是否已撤销 */
    private boolean revoked;

    /** 最大使用次数，null 表示无限 */
    private Integer maxUses;

    /** 已使用次数 */
    private Integer usedCount;

    /** 群聊 ID */
    private Long roomId;

    /** 群聊名称 */
    private String groupName;

    /** 群聊成员数 */
    private Integer memberCount;

    /** 群聊头像 */
    private String groupAvatar;

    /** 当前用户是否已是群成员 */
    private boolean isMember;
}
