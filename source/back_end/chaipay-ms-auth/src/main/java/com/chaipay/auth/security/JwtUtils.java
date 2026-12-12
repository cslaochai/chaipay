package com.chaipay.auth.security;

import com.chaipay.auth.entity.SysUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import javax.crypto.SecretKey;

/**
 * 无状态令牌：只放身份与角色编码，权限每次请求按角色重算。
 * 这样后台改了角色权限，下一次请求就生效，不用等 token 过期。
 */
@Component
public class JwtUtils {

    @Value("${chaipay.auth.jwt-secret}")
    private String secret;

    @Value("${chaipay.auth.expire-hours:8}")
    private long expireHours;

    private SecretKey key;

    @PostConstruct
    void init() {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("chaipay.auth.jwt-secret 至少 32 字节");
        }
        key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发 JWT，写入用户、角色与过期时间。
     */
    public String generate(SysUser user, List<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", String.valueOf(user.getId()))
                .claim("name", user.getRealName())
                .claim("dept", user.getDept())
                .claim("roles", roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expireHours * 3600)))
                .signWith(key)
                .compact();
    }

    /**
     * 解析并验签 JWT，失败抛异常。
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 令牌有效期（小时）。
     */
    public long expireHours() {
        return expireHours;
    }
}
