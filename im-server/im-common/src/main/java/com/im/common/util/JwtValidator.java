package com.im.common.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * JWT 验证工具类，用于验证 token 签名并提取用户信息。
 * 放在 im-common 模块以便 im-netty 和 im-service 共用。
 */
@Slf4j
public class JwtValidator {

    private final SecretKey signingKey;

    public JwtValidator(String secret) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalArgumentException("JWT secret 长度不足 256 位");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 验证 token 签名并提取 userId。
     *
     * @param token JWT token
     * @return userId，验证失败返回 null
     */
    public Long extractUserId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                return null;
            }

            return Long.parseLong(subject);
        } catch (JwtException | NumberFormatException e) {
            log.debug("JWT 验证失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 验证 token 是否有效。
     *
     * @param token JWT token
     * @return 是否有效
     */
    public boolean validateToken(String token) {
        return extractUserId(token) != null;
    }
}
