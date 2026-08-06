package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户会话实体 —— 记录用户每次登录的会话信息，用于多设备登录管理和安全审计。
 *
 * <p>设计决策：
 * <ul>
 *   <li>每个成功的 WebSocket 握手（JWT 校验通过）都会创建一条会话记录。一个用户可以有
 *       多条活跃会话（手机、PC、平板同时在线）。</li>
 *   <li>tokenHash 存储 JWT 的哈希值而非原始 token，防止数据库泄露时攻击者可直接使用 token。</li>
 *   <li>lastActive 用于判断会话是否还活跃：如果长时间未更新，服务端可以主动断开该会话，
 *       释放连接资源。</li>
 *   <li>deviceInfo 和 ipAddress 用于安全审计和多设备管理界面展示（如"在另一台设备上退出"）。</li>
 * </ul>
 *
 * @author im-service
 */
@Data
@TableName("im_user_session")
public class ImUserSession {

    /** 会话唯一标识 */
    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联的用户 ID */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long userId;

    /**
     * 设备信息，如 "iPhone 15 / iOS 18.1" 或 "Chrome 120 / Windows 11"。
     * 用于多设备管理界面展示，帮助用户识别自己的各设备会话。
     */
    private String deviceInfo;

    /** 客户端 IP 地址，用于安全审计和异地登录检测 */
    private String ipAddress;

    /** 登录时间（WebSocket 握手成功时刻） */
    private LocalDateTime loginAt;

    /**
     * 最近活跃时间。
     * 每次发送心跳包或消息时更新，用于判断会话是否仍存活。
     * 超过一定时间（如 5 分钟）未更新的会话视为超时，服务端可主动关闭连接。
     */
    private LocalDateTime lastActive;

    /**
     * JWT Token 的哈希值（SHA-256），不存储原始 Token。
     * 当用户在某一设备上执行"退出登录"时，可根据此哈希将该会话标记为失效。
     */
    private String tokenHash;
}
