package com.office.common.utils;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;

/**
 * JWT 签发与解析工具（W1.2.6，W1.3 登录接入）。
 *
 * <p>密钥通过配置 {@code app.jwt.secret} 注入（环境变量 JWT_SECRET），
 * 禁止硬编码；密钥长度不足 256 位时启动即失败（fail-fast）。</p>
 */
@Component
public class JwtUtils {

    /** 用户 ID 声明键 */
    private static final String CLAIM_USER_ID = "uid";

    private final SecretKey key;

    private final long expireSeconds;

    public JwtUtils(@Value("${app.jwt.secret}") String secret,
                    @Value("${app.jwt.expire-seconds}") long expireSeconds) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = expireSeconds;
    }

    /**
     * 签发 Token。
     *
     * @param userId   用户 ID
     * @param username 登录名（作为 subject）
     */
    public String createToken(Long userId, String username) {
        Date now = new Date();
        return Jwts.builder()
                .subject(username)
                .claim(CLAIM_USER_ID, userId)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireSeconds * 1000))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Token 有效期（秒），登录接口用于返回 expiresIn。
     */
    public long getExpireSeconds() {
        return expireSeconds;
    }

    /**
     * 解析 Token 获取用户 ID，无效或过期抛 401。
     */
    public Long getUserId(String token) {
        return parseClaims(token).get(CLAIM_USER_ID, Long.class);
    }

    /**
     * 解析 Token 获取登录名，无效或过期抛 401。
     */
    public String getUsername(String token) {
        return parseClaims(token).getSubject();
    }

    /**
     * 校验 Token 是否有效（不抛异常）。
     */
    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "Token 无效或已过期");
        }
    }
}
