package com.im.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * IM 用户实体 —— 系统的核心用户模型。
 *
 * <p>设计决策：
 * <ul>
 *   <li>主键使用 MyBatis-Plus 的 ASSIGN_ID 策略（雪花算法），避免分布式环境下主键冲突，
 *       同时对外序列化为 String，防止 JavaScript Number 精度丢失。</li>
 *   <li>密码使用 BCrypt 加密存储，数据库永不存储明文密码；前端传输密码时建议使用 RSA 二次加密。</li>
 *   <li>隐私设置（whoCanAddMe / whoCanSeePhone / whoCanSeeLastSeen）使用三档整型枚举：
 *       0=所有人, 1=仅好友, 2=不允许。放在用户表而非独立配置表，是为了减少 JOIN 查询，
 *       因为这些设置每次好友搜索、个人资料展示都需要读取。</li>
 *   <li>通知开关（notifySound / notifyPreview / notifyDesktop / notifyCall）独立控制，
 *       让用户可以精细调节不同类型通知，而非一刀切地关闭所有通知。</li>
 * </ul>
 *
 * @author im-service
 */
@Data
@TableName("im_user")
public class ImUser {

    /** 用户唯一标识，雪花算法生成，避免自增 ID 在分布式场景下的冲突和安全暴露问题 */
    @JsonSerialize(using = ToStringSerializer.class)
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 登录用户名，全局唯一，用于登录认证和搜索 */
    private String username;

    /** BCrypt 加密后的密码，禁止明文存储；前端向后端传输时应走 HTTPS 通道或额外 RSA 加密 */
    private String password;

    /** 显示昵称，用于聊天界面、好友列表等对外展示场景，允许重复 */
    private String nickname;

    /** 头像 URL，指向 OSS/CDN 上的图片资源，为空时前端展示默认头像 */
    private String avatar;

    /** 手机号，可用于手机号登录和密码找回；是否对外可见由 whoCanSeePhone 控制 */
    private String phone;

    /** 个人简介（Bio），展示在用户资料卡片中 */
    private String bio;

    /**
     * 谁可以添加我为好友的隐私策略：
     * 0 = 所有人都可以添加，1 = 仅共同群聊成员可添加，2 = 不允许任何人添加。
     * 默认值为 0，保护注重隐私的用户。
     */
    private Integer whoCanAddMe;

    /**
     * 谁可以看我的手机号：
     * 0 = 所有人可见，1 = 仅好友可见，2 = 不允许任何人查看。
     * 默认值为 0。
     */
    private Integer whoCanSeePhone;

    /**
     * 谁可以看到我的最后在线时间：
     * 0 = 所有人可见，1 = 仅好友可见，2 = 不允许任何人查看。
     * 默认值为 0。
     */
    private Integer whoCanSeeLastSeen;

    /** 邮箱，可用于找回密码和接收系统通知 */
    private String email;

    /**
     * 性别：0 = 未知/未设置，1 = 男，2 = 女。
     * 使用整型而非枚举是为了跨语言兼容（前端 JS 无原生枚举）。
     */
    private Integer gender;

    /** 生日日期，前端展示年龄或星座时使用；可为 null 表示未填写 */
    private java.time.LocalDate birthday;

    /** 新消息声音通知开关：0 = 关闭，1 = 开启，默认 1 */
    private Integer notifySound;

    /** 新消息通知预览（显示消息内容）：0 = 关闭，1 = 开启，默认 1 */
    private Integer notifyPreview;

    /** 桌面通知开关：0 = 关闭，1 = 开启，默认 1 */
    private Integer notifyDesktop;

    /** 语音/视频通话通知开关：0 = 关闭，1 = 开启，默认 1 */
    private Integer notifyCall;

    /**
     * 账号状态：0 = 封禁/禁用，1 = 正常。
     * 封禁用户不允许建立 WebSocket 连接和发送消息。
     */
    private Integer status;

    /**
     * 用户最后一次在线时间。
     * 每次 WebSocket 连接断开时更新，用于好友列表展示"最后在线"信息。
     * 前端展示时需根据 whoCanSeeLastSeen 隐私策略判断是否显示。
     */
    private LocalDateTime lastSeenAt;

    /** 注册时间，由数据库自动填充 */
    private LocalDateTime createdAt;

    /** 最后更新时间，每次修改用户资料时更新 */
    private LocalDateTime updatedAt;
}
