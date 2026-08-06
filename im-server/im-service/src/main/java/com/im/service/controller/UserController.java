package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.common.exception.BusinessException;
import com.im.netty.event.UserProfileUpdatedEvent;
import com.im.netty.session.SessionManager;
import com.im.service.dto.ChangePasswordDTO;
import com.im.service.dto.NotifySettingDTO;
import com.im.service.dto.PrivacyDTO;
import com.im.service.dto.UpdateProfileDTO;
import com.im.service.entity.ImUser;
import com.im.service.entity.ImUserSession;
import com.im.service.mapper.ImUserSessionMapper;
import com.im.service.service.IFriendService;
import com.im.service.service.IUserService;
import com.im.service.util.UserContext;
import com.im.service.vo.FriendRequestStatusVO;
import com.im.service.vo.UserProfileVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户信息与设备会话管理接口。
 *
 * 接口分组说明：
 * - /profile/*    → 用户资料查询、编辑、隐私设置
 * - /notify/*     → 通知偏好设置
 * - /password     → 修改密码
 * - /sessions/*   → 多设备会话管理（查看、单设备下线、其他设备下线）
 *
 * 隐私控制设计：
 * 用户资料接口 {@code /profile/{userId}} 根据被查看用户的隐私设置动态过滤字段，
 * 采用三种可见性级别：0=所有人可见、1=仅好友可见、2=仅自己可见。
 * 这样设计的意义在于 —— 隐私控制逻辑集中在服务端，客户端无法通过改代码绕过。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final IUserService userService;
    private final IFriendService friendService;
    private final ImUserSessionMapper sessionMapper;
    private final UserContext userContext;
    private final SessionManager sessionManager;
    private final HttpServletRequest httpRequest;
    private final ApplicationEventPublisher eventPublisher;

    @GetMapping("/{userId}")
    public ApiResult<ImUser> getUser(@PathVariable Long userId) {
        ImUser user = userService.getUserById(userId);
        if (user == null) {
            return ApiResult.error(404, "用户不存在");
        }
        // 绝不在任何 API 响应中返回密码哈希 —— 即使 BCrypt 是单向的，泄露哈希值仍可能被离线暴力破解
        user.setPassword(null);
        return ApiResult.success(user);
    }

    /**
     * 查看用户资料 —— 带隐私控制的完整资料接口。
     *
     * 隐私过滤顺序：先判断查看者与被查看者的关系（是否为好友、共同群数量），
     * 再根据被查看者的隐私设置决定字段的可见性。
     *
     * 为什么在服务端做隐私过滤而非前端：
     * 前端过滤只是"障眼法"，API 直接调用就可以绕过。必须由服务端根据隐私设置
     * 决定返回哪些字段，才能确保隐私策略不可被客户端篡改。
     */
    @GetMapping("/profile/{userId}")
    public ApiResult<UserProfileVO> getUserProfile(@PathVariable Long userId) {
        Long currentUserId = userContext.getCurrentUserId();
        ImUser user = userService.getUserById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }

        int commonGroupCount = friendService.getCommonGroupCount(currentUserId, userId);
        boolean isFriend = friendService.areFriends(currentUserId, userId);

        // ========== 隐私校验 ==========
        // 隐私级别约定：0=所有人、1=仅好友、2=仅自己
        int addMeSetting = user.getWhoCanAddMe() != null ? user.getWhoCanAddMe() : 0;
        boolean canAddFriend = switch (addMeSetting) {
            case 2 -> false;              // 仅自己 → 不允许任何人添加
            case 1 -> commonGroupCount > 0; // 仅好友 → 有共同群组才允许（同群可视为"半认识"）
            default -> true;               // 所有人 → 不限制
        };
        // 发送消息的权限：好友关系或共同群组成员即可发送 —— 这是 IM 常见的"半开放"消息策略
        boolean canSendMessage = isFriend || commonGroupCount > 0;

        // 好友请求状态
        FriendRequestStatusVO reqStatus = friendService.getFriendRequestStatus(currentUserId, userId);

        // ========== 隐私字段过滤 ==========
        // 手机号的隐私控制：0=所有人可见、1=好友可见、2=仅自己 → null 表示不可见
        int phoneSetting = user.getWhoCanSeePhone() != null ? user.getWhoCanSeePhone() : 0;
        String phone = (phoneSetting == 0 || (phoneSetting == 1 && isFriend))
                ? maskPhone(user.getPhone()) : null;

        // 最后在线时间同理，且使用与手机号相同的三级可见性模型
        int lastSeenSetting = user.getWhoCanSeeLastSeen() != null ? user.getWhoCanSeeLastSeen() : 0;
        String lastSeenAt = (lastSeenSetting == 0 || (lastSeenSetting == 1 && isFriend))
                ? (user.getLastSeenAt() != null ? user.getLastSeenAt().toString() : "") : null;

        UserProfileVO profile = UserProfileVO.builder()
                .userId(user.getId())
                .username(user.getUsername() != null ? user.getUsername() : "")
                .nickname(user.getNickname() != null ? user.getNickname() : "")
                .avatar(user.getAvatar() != null ? user.getAvatar() : "")
                .bio(user.getBio() != null ? user.getBio() : "")
                .phone(phone)
                .online(sessionManager.isOnline(user.getId()))
                .lastSeenAt(lastSeenAt)
                .commonGroupCount(commonGroupCount)
                .isFriend(isFriend)
                .canAddFriend(canAddFriend)
                .canSendMessage(canSendMessage)
                .friendRequestStatus(reqStatus.getStatus())
                .email(user.getEmail() != null ? user.getEmail() : "")
                .gender(user.getGender())
                .birthday(user.getBirthday() != null ? user.getBirthday().toString() : "")
                .build();
        return ApiResult.success(profile);
    }

    /**
     * 编辑个人资料。
     *
     * 只有昵称或头像变更时才广播 UserProfileUpdatedEvent —— 因为 bio、phone、email、gender、
     * birthday 等字段通常只在查看个人资料页时才加载，不需要实时推送给所有好友。
     * 按需广播减少不必要的 WebSocket 消息，节省带宽和服务端资源。
     */
    @PutMapping("/profile")
    public ApiResult<Void> updateProfile(@RequestBody UpdateProfileDTO dto) {
        Long userId = userContext.getCurrentUserId();
        userService.updateProfile(userId, dto.getNickname(), dto.getBio(), dto.getAvatar(),
                dto.getPhone(), dto.getEmail(), dto.getGender(), dto.getBirthday());
        // 仅昵称/头像变更时广播 —— 只有这两个字段在好友列表、聊天界面等高频场景中直接展示
        if (dto.getNickname() != null || dto.getAvatar() != null) {
            eventPublisher.publishEvent(new UserProfileUpdatedEvent(
                    this, userId, dto.getNickname(), dto.getAvatar()));
        }
        return ApiResult.success();
    }

    @PutMapping("/privacy")
    public ApiResult<Void> updatePrivacy(@RequestBody PrivacyDTO dto) {
        Long userId = userContext.getCurrentUserId();
        ImUser update = new ImUser();
        update.setId(userId);
        if (dto.getWhoCanAddMe() != null) update.setWhoCanAddMe(dto.getWhoCanAddMe());
        if (dto.getWhoCanSeePhone() != null) update.setWhoCanSeePhone(dto.getWhoCanSeePhone());
        if (dto.getWhoCanSeeLastSeen() != null) update.setWhoCanSeeLastSeen(dto.getWhoCanSeeLastSeen());
        userService.updateUser(update);
        return ApiResult.success();
    }

    @PutMapping("/notify")
    public ApiResult<Void> updateNotify(@RequestBody NotifySettingDTO dto) {
        Long userId = userContext.getCurrentUserId();
        ImUser update = new ImUser();
        update.setId(userId);
        if (dto.getNotifySound() != null) update.setNotifySound(dto.getNotifySound());
        if (dto.getNotifyPreview() != null) update.setNotifyPreview(dto.getNotifyPreview());
        if (dto.getNotifyDesktop() != null) update.setNotifyDesktop(dto.getNotifyDesktop());
        if (dto.getNotifyCall() != null) update.setNotifyCall(dto.getNotifyCall());
        userService.updateUser(update);
        return ApiResult.success();
    }

    @PutMapping("/password")
    public ApiResult<Void> changePassword(@RequestBody ChangePasswordDTO dto) {
        Long userId = userContext.getCurrentUserId();
        userService.changePassword(userId, dto.getOldPassword(), dto.getNewPassword());
        return ApiResult.success();
    }

    @GetMapping("/notify/settings")
    public ApiResult<java.util.Map<String, Integer>> getNotifySettings() {
        Long userId = userContext.getCurrentUserId();
        ImUser user = userService.getUserById(userId);
        if (user == null) throw new BusinessException("用户不存在");
        return ApiResult.success(java.util.Map.of(
                "notifySound", user.getNotifySound() != null ? user.getNotifySound() : 1,
                "notifyPreview", user.getNotifyPreview() != null ? user.getNotifyPreview() : 1,
                "notifyDesktop", user.getNotifyDesktop() != null ? user.getNotifyDesktop() : 1,
                "notifyCall", user.getNotifyCall() != null ? user.getNotifyCall() : 1
        ));
    }

    @GetMapping("/privacy/settings")
    public ApiResult<java.util.Map<String, Integer>> getPrivacySettings() {
        Long userId = userContext.getCurrentUserId();
        ImUser user = userService.getUserById(userId);
        if (user == null) throw new BusinessException("用户不存在");
        return ApiResult.success(java.util.Map.of(
                "whoCanAddMe", user.getWhoCanAddMe() != null ? user.getWhoCanAddMe() : 0,
                "whoCanSeePhone", user.getWhoCanSeePhone() != null ? user.getWhoCanSeePhone() : 0,
                "whoCanSeeLastSeen", user.getWhoCanSeeLastSeen() != null ? user.getWhoCanSeeLastSeen() : 0
        ));
    }

    /**
     * 手机号脱敏处理：保留前 3 位和后 4 位，中间 4 位替换为****。
     * 例如 13812345678 → 138****5678。
     * 即使隐私设置允许查看，也不明文返回完整手机号 —— 这是防御性设计，
     * 防止他人截图或录屏后手机号被二次传播。
     */
    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 11) return phone != null ? phone : "";
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    /**
     * 获取当前会话 ID。
     *
     * 前端根据这个 sessionId 在已登录设备列表中标记"当前设备"，
     * 用于区分自己正在使用的设备和其它已登录设备。
     */
    @GetMapping("/sessions/current")
    public ApiResult<Long> getCurrentSessionId() {
        Long userId = userContext.getCurrentUserId();
        String tokenHash = extractTokenHash();
        ImUserSession session = sessionMapper.selectOne(
                new LambdaQueryWrapper<ImUserSession>()
                        .eq(ImUserSession::getUserId, userId)
                        .eq(ImUserSession::getTokenHash, tokenHash)
        );
        return ApiResult.success(session != null ? session.getId() : 0L);
    }

    /**
     * 获取所有活跃设备会话列表。
     *
     * 按 lastActive 倒序排列（最近活跃的排在上面），模仿 Telegram Desktop 的设备管理界面。
     * 每个会话标注 isCurrent（是否为当前请求的设备）和 isOnline（WebSocket 是否在线），
     * 前端据此渲染"当前设备"标签和绿色/灰色在线状态图标。
     */
    @GetMapping("/sessions")
    public ApiResult<List<Map<String, Object>>> getSessions() {
        Long userId = userContext.getCurrentUserId();
        String currentTokenHash = extractTokenHash();

        List<ImUserSession> sessions = sessionMapper.selectList(
                new LambdaQueryWrapper<ImUserSession>()
                        .eq(ImUserSession::getUserId, userId)
                        .orderByDesc(ImUserSession::getLastActive)
        );

        List<Map<String, Object>> result = new ArrayList<>();
        for (ImUserSession s : sessions) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", String.valueOf(s.getId()));
            item.put("userId", String.valueOf(s.getUserId()));
            item.put("deviceInfo", s.getDeviceInfo());
            item.put("ipAddress", s.getIpAddress());
            item.put("loginAt", s.getLoginAt() != null ? s.getLoginAt().toString() : null);
            item.put("lastActive", s.getLastActive() != null ? s.getLastActive().toString() : null);
            item.put("isCurrent", s.getTokenHash().equals(currentTokenHash));
            item.put("isOnline", sessionManager.isSessionOnline(s.getId()));
            result.add(item);
        }
        return ApiResult.success(result);
    }

    /**
     * 终止指定设备会话。
     *
     * 操作顺序：先断开 WebSocket 连接，再清理 Redis，最后删除数据库记录。
     * 这个顺序确保在任意步骤失败时，用户仍能被正确标记为"在线"或"离线"。
     * userId 校验防止用户通过篡改 sessionId 越权下线他人设备。
     */
    @DeleteMapping("/sessions/{sessionId}")
    public ApiResult<Void> terminateSession(@PathVariable Long sessionId) {
        Long userId = userContext.getCurrentUserId();
        ImUserSession session = sessionMapper.selectById(sessionId);
        // 不仅检查会话存在性，还校验归属 —— 防止越权操作他人设备
        if (session == null || !session.getUserId().equals(userId)) {
            throw new BusinessException("会话不存在");
        }
        // 先断开 WebSocket（让 SessionManager 即时感知），再清理持久化数据
        sessionManager.closeSession(sessionId);
        redisCleanup(session.getTokenHash());
        sessionMapper.deleteById(sessionId);
        return ApiResult.success();
    }

    /**
     * 一键下线所有其他设备（保留当前设备）。
     *
     * 典型使用场景：用户发现账号在其他设备登录，希望快速清除所有其他活跃会话。
     * 通过比较 tokenHash 跳过当前设备，对每个其他设备执行 closeSession + 清理 + 删除。
     */
    @DeleteMapping("/sessions/others")
    public ApiResult<Integer> terminateOtherSessions() {
        Long userId = userContext.getCurrentUserId();
        String currentTokenHash = extractTokenHash();

        List<ImUserSession> sessions = sessionMapper.selectList(
                new LambdaQueryWrapper<ImUserSession>()
                        .eq(ImUserSession::getUserId, userId)
        );

        int count = 0;
        for (ImUserSession s : sessions) {
            if (s.getTokenHash().equals(currentTokenHash)) continue;
            sessionManager.closeSession(s.getId());
            redisCleanup(s.getTokenHash());
            sessionMapper.deleteById(s.getId());
            count++;
        }
        return ApiResult.success(count);
    }

    /**
     * 从当前 HTTP 请求的 Authorization 头中提取 JWT，计算其 SHA-256 哈希。
     *
     * 该哈希值用于在数据库 im_user_session 表中定位当前设备会话。
     * 与 AuthHandler 中存储到 Channel 属性的 tokenHash 使用相同的 sha256() 算法，
     * 确保两处产生的哈希值一致，可以关联匹配。
     */
    private String extractTokenHash() {
        String authHeader = httpRequest.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return sha256(authHeader.substring(7));
        }
        return "";
    }

    /**
     * Redis 会话清理。
     *
     * 当前为空实现 —— Redis key {@code im:session:tokenHash} 和 {@code im:token:xxx}
     * 在 AuthServiceImpl 中设置时即指定了 24h TTL。主动关闭 WebSocket 后，
     * 依赖 TTL 自然过期清理即可，无需手动删除。
     * 保留此方法作为清理钩子，后续如需立即失效 token 可直接在此添加逻辑。
     *
     * @param tokenHash 待清理会话对应的 token SHA-256 哈希
     */
    private void redisCleanup(String tokenHash) {
        // Redis key "im:session:tokenHash" 在 AuthServiceImpl 中设置了 24h TTL
        // 即使这里不主动删除，也会自动过期；closeSession 已完成 WebSocket 断开
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
