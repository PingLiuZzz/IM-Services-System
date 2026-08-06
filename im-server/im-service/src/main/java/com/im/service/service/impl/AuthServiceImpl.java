package com.im.service.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.common.dto.LoginRequest;
import com.im.common.dto.RegisterRequest;
import com.im.common.exception.BusinessException;
import com.im.service.entity.ImUser;
import com.im.service.entity.ImUserSession;
import com.im.service.entity.ImChatRoom;
import com.im.service.mapper.ImChatRoomMapper;
import com.im.service.mapper.ImUserMapper;
import com.im.service.mapper.ImUserSessionMapper;
import com.im.service.service.IAuthService;
import com.im.service.service.IChatRoomService;
import com.im.service.util.DeviceUtil;
import com.im.service.util.JwtUtil;
import com.im.service.vo.LoginVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 认证服务实现 —— 负责用户登录、注册以及登录后的 Token/会话 生命周期管理。
 *
 * 核心设计决策：
 *
 * 1. 密码存储：使用 BCrypt 单向哈希，即使数据库泄露也无法还原明文密码。
 *
 * 2. Token 双存储策略（Redis + 数据库）：
 *    - Redis（主路径）：Netty AuthHandler 在 WebSocket 握手时从 Redis 校验 JWT，
 *      因为 Netty 层无法直接访问 MySQL（模块隔离），且 Redis O(1) 查询延迟远低于 DB。
 *    - 数据库（持久化路径）：im_user_session 表记录每次登录的设备信息，
 *      支持"已登录设备管理"和"强制下线其他设备"功能。
 *
 * 3. Token Hash 关联机制：
 *    登录时将 token 的 SHA-256 哈希存入 Redis 键 {@code im:session:tokenHash}，
 *    映射到 session_id。当 WebSocket 连接建立时，Netty AuthHandler 计算同样的哈希
 *    并存为 Channel 属性，UserOnlineListener 读取后从 Redis 查到 sessionId，
 *    完成 Channel ↔ Session 的关联。这样即使在 im-netty 和 im-service 模块分离的
 *    架构下也能实现跨模块的会话关联。
 *
 * 4. Token 有效期 24 小时：兼顾安全（过期需重新登录）和用户体验（不需要频繁登录）。
 */
@Service("authService")
@RequiredArgsConstructor
public class AuthServiceImpl implements IAuthService {

    private final ImUserMapper userMapper;
    private final ImUserSessionMapper sessionMapper;
    private final ImChatRoomMapper chatRoomMapper;
    private final IChatRoomService chatRoomService;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;
    private final HttpServletRequest httpRequest;

    /** Token 有效期 24 小时 —— 兼顾安全与用户体验 */
    private static final long TOKEN_EXPIRE_HOURS = 24;

    /**
     * 用户登录。
     * 校验顺序：存在性 → 密码正确性 → 账号状态。按这个顺序是为了尽早失败，
     * 避免对不存在的用户做 BCrypt 运算（BCrypt 是有意设计为计算密集型的密码哈希算法）。
     */
    @Override
    public LoginVO login(LoginRequest request) {
        ImUser user = userMapper.selectOne(
                new LambdaQueryWrapper<ImUser>().eq(ImUser::getUsername, request.getUsername())
        );
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        if (!BCrypt.checkpw(request.getPassword(), user.getPassword())) {
            throw new BusinessException("密码错误");
        }
        if (user.getStatus() == 0) {
            throw new BusinessException("账号已被禁用");
        }

        return buildLoginResult(user);
    }

    /**
     * 用户注册。
     *
     * 并发安全策略：使用数据库唯一索引 + 应用层双重检查。
     * 应用层再次检查用户名是否存在（第一次检查在 Controller 层），加上 MySQL 的
     * UNIQUE 索引作为最后防线。单靠数据库 UNIQUE 约束抛异常的话，事务会被回滚，
     * 用户体验较差；应用层提前检查可以给出友好的中文错误提示。
     */
    @Override
    @Transactional
    public LoginVO register(RegisterRequest request) {
        // 应用层二次校验 —— 防止在"前端检查"到"实际插入"之间的并发窗口期出现重名
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<ImUser>().eq(ImUser::getUsername, request.getUsername())
        );
        if (count > 0) {
            throw new BusinessException("用户名已存在");
        }

        ImUser user = new ImUser();
        user.setUsername(request.getUsername());
        // BCrypt.hashpw() 内部自动生成随机盐值，即使两个用户设置相同密码，存储的哈希值也不同
        user.setPassword(BCrypt.hashpw(request.getPassword()));
        user.setNickname(request.getNickname());
        user.setAvatar("");
        user.setStatus(1);
        userMapper.insert(user);

        // 新注册用户自动加入所有公共聊天室，确保注册后即可参与群聊
        joinPublicRooms(user.getId());

        return buildLoginResult(user);
    }

    /**
     * 构建登录/注册的返回结果，完成 Token 生成、Redis 缓存、数据库会话记录的完整链路。
     *
     * 步骤顺序有讲究 —— 必须先 insert 会话记录拿到 sessionId，再写入 Redis，
     * 因为 Redis key {@code im:session:tokenHash} 的 value 就是 sessionId。
     */
    private LoginVO buildLoginResult(ImUser user) {
        String token = jwtUtil.generateToken(user.getId(), user.getUsername());

        // 将 token 写入 Redis，供 Netty AuthHandler 在 WebSocket 握手时校验。
        // 为什么用 Redis 而不是数据库：im-netty 模块不依赖 im-service 的 Mapper，
        // 两个模块唯一的共享中间件是 Redis，所以在线校验只能走 Redis。
        redisTemplate.opsForValue().set(
                "im:token:" + token,
                String.valueOf(user.getId()),
                TOKEN_EXPIRE_HOURS, TimeUnit.HOURS
        );

        // 创建设备会话记录 —— 持久化到 im_user_session 表，支持"已登录设备管理"
        String tokenHash = sha256(token);
        String deviceInfo = DeviceUtil.parseDeviceInfo(httpRequest);
        String ipAddress = DeviceUtil.extractIp(httpRequest);
        LocalDateTime now = LocalDateTime.now();

        ImUserSession session = new ImUserSession();
        session.setUserId(user.getId());
        session.setDeviceInfo(deviceInfo);
        session.setIpAddress(ipAddress);
        session.setLoginAt(now);
        session.setLastActive(now);
        // 存哈希值而非原始 token：即使数据库泄露，攻击者也无法用哈希值伪造 JWT
        session.setTokenHash(tokenHash);
        sessionMapper.insert(session);

        // 将 tokenHash → sessionId 的映射写入 Redis。
        // 当 WebSocket 连接建立成功时，UserOnlineListener 从 Channel 属性中
        // 读取 tokenHash，再通过这个 Redis key 找到 sessionId，完成关联。
        redisTemplate.opsForValue().set(
                "im:session:" + tokenHash,
                String.valueOf(session.getId()),
                TOKEN_EXPIRE_HOURS, TimeUnit.HOURS
        );

        return LoginVO.builder()
                .token(token)
                .userId(user.getId())
                .sessionId(session.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .avatar(user.getAvatar())
                .phone(user.getPhone() != null ? user.getPhone() : "")
                .bio(user.getBio() != null ? user.getBio() : "")
                .email(user.getEmail() != null ? user.getEmail() : "")
                .gender(user.getGender())
                .birthday(user.getBirthday() != null ? user.getBirthday().toString() : "")
                .lastSeenAt(user.getLastSeenAt() != null ? user.getLastSeenAt().toString() : "")
                .build();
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

    /**
     * 新注册用户自动加入所有启用的公共聊天室，确保注册后即可参与群聊。
     * 放在同一个事务中执行，加入失败则注册回滚，保证数据一致性。
     */
    private void joinPublicRooms(Long userId) {
        List<ImChatRoom> publicRooms = chatRoomMapper.selectList(
                new LambdaQueryWrapper<ImChatRoom>()
                        .eq(ImChatRoom::getRoomType, 0)
                        .eq(ImChatRoom::getStatus, 1)
        );
        for (ImChatRoom room : publicRooms) {
            chatRoomService.joinRoom(room.getId(), userId);
        }
    }
}
