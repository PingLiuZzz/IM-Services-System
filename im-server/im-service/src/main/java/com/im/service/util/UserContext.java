package com.im.service.util;

import com.im.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 从 HTTP 请求的 Authorization 头中解析当前登录用户 ID。
 * 避免 Controller 层重复写 JWT 解析逻辑。
 */
@Component
@RequiredArgsConstructor
public class UserContext {

    private final JwtUtil jwtUtil;

    public Long getCurrentUserId() {
        HttpServletRequest request = getCurrentRequest();
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new BusinessException(401, "未登录");
        }
        String token = authHeader.substring(7);
        try {
            return jwtUtil.getUserIdFromToken(token);
        } catch (io.jsonwebtoken.ExpiredJwtException e) {
            throw new BusinessException(401, "登录已过期，请重新登录");
        }
    }

    private HttpServletRequest getCurrentRequest() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new BusinessException(401, "非 HTTP 请求上下文");
        }
        return attrs.getRequest();
    }
}
