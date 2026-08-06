package com.im.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.common.exception.BusinessException;
import com.im.service.entity.ImUser;
import com.im.service.mapper.ImUserMapper;
import com.im.service.service.IUserService;
import cn.hutool.crypto.digest.BCrypt;
import com.im.service.service.IFriendService;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户服务实现类 —— 用户相关核心业务逻辑的实现。
 *
 * <p>关键设计说明：
 * <ul>
 *   <li>UserServiceImpl 和 FriendServiceImpl 存在循环依赖（用户服务需要查好友关系来判断隐私权限，
 *       好友服务也需要查用户信息），因此 FriendService 注入使用了 @Lazy 延迟加载，
 *       Spring 会在 Bean 初始化后注入代理对象而非立即创建实例。</li>
 *   <li>updateProfile 采用 null-safe 增量更新策略：仅更新传入的非 null 字段，
 *       这允许前端在修改个人资料时只需要传递变更的字段，减少网络传输量。</li>
 *   <li>updateLastSeen 使用字段级更新（new ImUser() + setId）：因为此方法调用频率很高
 *       （每次 WebSocket 断开），全量查询+更新的开销太大。</li>
 *   <li>隐私权限判断使用 Java 17 的 switch 表达式，比传统的 if-else 更清晰且不会被新增状态值
 *       遗漏处理（编译器会检查 switch 的完备性）。</li>
 *   <li>BCrypt 密码哈希使用 Hutool 工具库的封装，salt 由 BCrypt 自动管理，安全可靠。</li>
 * </ul>
 *
 * @author im-service
 */
@Service("userService")
public class UserServiceImpl implements IUserService {

    private final ImUserMapper userMapper;
    /** @Lazy 延迟注入解决与 FriendServiceImpl 的循环依赖 */
    private final IFriendService friendService;

    public UserServiceImpl(ImUserMapper userMapper, @Lazy IFriendService friendService) {
        this.userMapper = userMapper;
        this.friendService = friendService;
    }

    @Override
    public ImUser getUserById(Long userId) {
        return userMapper.selectById(userId);
    }

    @Override
    public List<ImUser> getUsersByIds(List<Long> userIds) {
        return userMapper.selectBatchIds(userIds);
    }

    @Override
    public ImUser getUserByUsername(String username) {
        // LambdaQueryWrapper 保证字段名的类型安全，避免字段名 Magic String
        return userMapper.selectOne(
                new LambdaQueryWrapper<ImUser>().eq(ImUser::getUsername, username)
        );
    }

    @Override
    public List<ImUser> searchByKeyword(String keyword, int limit) {
        // 只搜索状态正常的用户（status=1），封禁用户不出现在搜索结果中
        // 使用 and/or 组合实现多字段模糊匹配（用户名或昵称任意匹配即可）
        // LIMIT 限制返回数量，防止前端未做分页时一次返回海量数据
        return userMapper.selectList(
                new LambdaQueryWrapper<ImUser>()
                        .eq(ImUser::getStatus, 1)
                        .and(w -> w.like(ImUser::getUsername, keyword)
                                .or().like(ImUser::getNickname, keyword))
                        .last("LIMIT " + limit)
        );
    }

    @Override
    public void updateProfile(Long userId, String nickname, String bio, String avatar,
                              String phone, String email, Integer gender, LocalDate birthday) {
        // 先查询用户确保存在，避免 updateById 静默更新不存在的记录
        ImUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        // null-safe 增量更新：仅更新传入的非 null 字段，保留未传入字段的原值
        // 这样设计是为了让前端能发送部分字段更新请求
        if (nickname != null) user.setNickname(nickname);
        if (bio != null) user.setBio(bio);
        if (avatar != null) user.setAvatar(avatar);
        if (phone != null) user.setPhone(phone);
        if (email != null) user.setEmail(email);
        if (gender != null) user.setGender(gender);
        if (birthday != null) user.setBirthday(birthday);
        userMapper.updateById(user);
    }

    @Override
    public void updateLastSeen(Long userId) {
        // 使用字段级更新而非全量查询+更新：
        // 此方法在 WebSocket 每次断开时调用，频率极高，
        // 全量查询会带来不必要的数据库 IO 开销
        ImUser user = new ImUser();
        user.setId(userId);
        user.setLastSeenAt(LocalDateTime.now());
        userMapper.updateById(user);
    }

    @Override
    public void updateUser(ImUser user) {
        userMapper.updateById(user);
    }

    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        // 必须验证旧密码，防止恶意修改密码（如用户未退出登录时他人操作）
        ImUser user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException("用户不存在");
        if (!BCrypt.checkpw(oldPassword, user.getPassword())) {
            throw new BusinessException("旧密码不正确");
        }
        // BCrypt.hashpw 自动生成随机 salt 并包含在结果哈希中，
        // 无需额外管理 salt 字段
        user.setPassword(BCrypt.hashpw(newPassword));
        userMapper.updateById(user);
    }

    @Override
    public boolean canAddFriend(Long currentUserId, Long targetUserId) {
        ImUser target = userMapper.selectById(targetUserId);
        if (target == null) return false;
        // 隐私设置默认为 0（所有人），防御性取默认值
        int setting = target.getWhoCanAddMe() != null ? target.getWhoCanAddMe() : 0;
        return switch (setting) {
            // 2 = 不允许任何人添加
            case 2 -> false;
            // 1 = 仅共同群聊成员可添加：需查询两人是否有共同群聊
            case 1 -> friendService.getCommonGroupCount(currentUserId, targetUserId) > 0;
            // 0 = 所有人都可以添加（默认值）
            default -> true;
        };
    }

    @Override
    public boolean canSeePhone(Long currentUserId, Long targetUserId) {
        ImUser target = userMapper.selectById(targetUserId);
        if (target == null) return false;
        int setting = target.getWhoCanSeePhone() != null ? target.getWhoCanSeePhone() : 0;
        return switch (setting) {
            // 2 = 不允许任何人查看
            case 2 -> false;
            // 1 = 仅好友可见：需校验双方是否为好友关系
            case 1 -> friendService.areFriends(currentUserId, targetUserId);
            // 0 = 所有人可见（默认值）
            default -> true;
        };
    }

    @Override
    public boolean canSeeLastSeen(Long currentUserId, Long targetUserId) {
        ImUser target = userMapper.selectById(targetUserId);
        if (target == null) return false;
        int setting = target.getWhoCanSeeLastSeen() != null ? target.getWhoCanSeeLastSeen() : 0;
        return switch (setting) {
            // 2 = 不允许任何人查看
            case 2 -> false;
            // 1 = 仅好友可见
            case 1 -> friendService.areFriends(currentUserId, targetUserId);
            // 0 = 所有人可见（默认值）
            default -> true;
        };
    }
}
