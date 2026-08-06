package com.im.service.service;

import com.im.service.entity.ImUser;

import java.time.LocalDate;
import java.util.List;

/**
 * 用户服务接口 —— 定义用户相关的核心业务操作。
 *
 * <p>职责范围：
 * <ul>
 *   <li>用户信息查询（按 ID、用户名、关键词搜索）</li>
 *   <li>个人资料编辑</li>
 *   <li>密码修改（需验证旧密码）</li>
 *   <li>隐私权限判断（好友添加、手机号查看、最后在线时间查看）</li>
 *   <li>在线状态维护（更新最后在线时间）</li>
 * </ul>
 *
 * @author im-service
 */
public interface IUserService {

    /**
     * 根据用户 ID 查询单个用户。
     * 用于个人资料页展示、消息发送者信息填充等场景。
     */
    ImUser getUserById(Long userId);

    /**
     * 根据 ID 列表批量查询用户。
     * 用于群成员列表展示、批量获取消息发送者信息等场景，
     * 批量查询避免 N+1 问题。
     */
    List<ImUser> getUsersByIds(List<Long> userIds);

    /**
     * 根据用户名精确查询用户。
     * 登录认证时用于查找用户并校验密码。
     */
    ImUser getUserByUsername(String username);

    /**
     * 根据关键词模糊搜索用户。
     * 仅搜索状态正常（status=1）的用户，匹配用户名和昵称。
     * 用于好友搜索、群成员搜索等前端搜索框场景。
     *
     * @param keyword 搜索关键词（匹配 username 或 nickname）
     * @param limit   最大返回条数，防止全表扫描返回过多数据
     */
    List<ImUser> searchByKeyword(String keyword, int limit);

    /**
     * 更新用户个人资料（昵称、简介、头像、手机号、邮箱、性别、生日）。
     * 方法使用 null-safe 增量更新：只更新非 null 字段，未传入的字段保持原值不变。
     * 这样设计是为了支持前端"部分更新"的场景，前端只需要传修改过的字段。
     */
    void updateProfile(Long userId, String nickname, String bio, String avatar,
                       String phone, String email, Integer gender, LocalDate birthday);

    /**
     * 更新用户最后在线时间为当前时间。
     * 每次 WebSocket 连接断开时调用，以及在用户主动关闭 App 时调用。
     * 频繁写入，因此使用轻量的字段级更新而非全量更新。
     */
    void updateLastSeen(Long userId);

    /**
     * 通用用户更新方法，用于非业务场景的字段修改。
     * 注意：大多数业务场景应使用 updateProfile 或 changePassword，
     * 此方法仅在特殊管理操作中使用。
     */
    void updateUser(ImUser user);

    /**
     * 修改用户密码。
     * 需要验证旧密码是否正确，防止他人恶意修改。
     * 新密码使用 BCrypt 哈希后存储，不存储明文。
     *
     * @throws BusinessException 当旧密码不正确时抛出
     */
    void changePassword(Long userId, String oldPassword, String newPassword);

    /**
     * 判断当前用户是否可以向目标用户发送好友申请。
     * 根据目标用户的 whoCanAddMe 隐私设置（0=所有人, 1=仅共同群聊, 2=不允许）
     * 做出判断。如果设置为 1，还需要查询两人是否有共同群聊。
     */
    boolean canAddFriend(Long currentUserId, Long targetUserId);

    /**
     * 判断当前用户是否可以查看目标用户的手机号。
     * 根据目标用户的 whoCanSeePhone 隐私设置（0=所有人, 1=仅好友, 2=不允许）
     * 以及双方是否为好友关系做出判断。
     */
    boolean canSeePhone(Long currentUserId, Long targetUserId);

    /**
     * 判断当前用户是否可以查看目标用户的最后在线时间。
     * 根据目标用户的 whoCanSeeLastSeen 隐私设置（0=所有人, 1=仅好友, 2=不允许）
     * 以及双方是否为好友关系做出判断。
     */
    boolean canSeeLastSeen(Long currentUserId, Long targetUserId);
}
