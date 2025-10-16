package com.cfy.nettychat.security.service;

import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.security.jwt.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;


/**
 * 认证和签发JWT.
 */
@Service
public class JwtTokenService {

    private final JwtProperties properties;
    private SecretKey signingKey;

    public JwtTokenService(JwtProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        this.signingKey = buildSigningKey(properties.getSecret());
    }

    public TokenPair issueTokenPair(String username) {
        JwtToken accessToken = buildToken(username, JwtTokenType.ACCESS, properties.getAccessTokenTtl());
        JwtToken refreshToken = buildToken(username, JwtTokenType.REFRESH, properties.getRefreshTokenTtl());
        return new TokenPair(accessToken, refreshToken);
    }

    public JwtTokenClaims parseAccessToken(String token) {
        return parseToken(token, JwtTokenType.ACCESS);
    }

    public JwtTokenClaims parseRefreshToken(String token) {
        return parseToken(token, JwtTokenType.REFRESH);
    }

    private JwtTokenClaims parseToken(String token, JwtTokenType expectedType) {
        if (!StringUtils.hasText(token)) {
            throw new BusinessException("缺少身份凭证");
        }
        try {
            Claims claims = Jwts.parser()
                    .requireIssuer(properties.getIssuer())
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            JwtTokenType actualType = JwtTokenType.valueOf(claims.get("type", String.class));
            if (actualType != expectedType) {
                throw new BusinessException("凭证类型不正确");
            }
            Instant expiresAt = claims.getExpiration().toInstant();
            Instant now = Instant.now();
            if (expiresAt.isBefore(now)) {
                throw new BusinessException("凭证已过期，请重新登录");
            }
            return new JwtTokenClaims(
                    claims.getSubject(),
                    claims.getIssuedAt().toInstant(),
                    expiresAt,
                    claims.getId(),
                    actualType
            );
        } catch (IllegalArgumentException | JwtException ex) {
            throw new BusinessException("凭证无效，请重新登录");
        }
    }

    private JwtToken buildToken(String username, JwtTokenType type, Duration ttl) {
        if (!StringUtils.hasText(username)) {
            throw new BusinessException("用户名不能为空");
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ttl);
        String tokenId = null;
        var builder = Jwts.builder()
                .issuer(properties.getIssuer())
                .subject(username)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claim("type", type.name());
        if (type == JwtTokenType.REFRESH) {
            tokenId = UUID.randomUUID().toString();
            builder.id(tokenId);
        }
        String token = builder
                .signWith(signingKey)
                .compact();
        return new JwtToken(token, expiresAt, tokenId, type);
    }

    /**
     * REFACTORED: 构建签名密钥，并使用现代JJWT API进行安全检查。
     */
    private SecretKey buildSigningKey(String secret) {
        if (!StringUtils.hasText(secret)) {
            throw new IllegalArgumentException("JWT secret must not be empty in your configuration.");
        }
        // 解码 secret 字符串为字节数组
        byte[] keyBytes = decodeSecret(secret.trim());

        try {
            // 使用 JJWT 的工厂方法创建 SecretKey。
            // 这个方法会内部检查密钥长度是否满足 HMAC-SHA 算法的最低安全要求。
            // 如果密钥太弱，它会抛出 WeakKeyException。
            return Keys.hmacShaKeyFor(keyBytes);
        } catch (WeakKeyException e) {
            // 捕获 WeakKeyException 并抛出一个更明确的异常，指导开发者如何修复。
            throw new IllegalArgumentException(
                    "The configured JWT secret key is too weak. " +
                            "It must be at least 256 bits for HMAC-SHA algorithms. " +
                            "Please provide a longer, securely generated, and preferably Base64-encoded secret key.", e);
        }
    }

    /**
     * 仅将字符串转换为字节数组，不做任何安全检查或填充。
     */
    private byte[] decodeSecret(String rawSecret) {
        try {
            // 优先尝试将 secret 视为 Base64 编码的字符串进行解码
            return Decoders.BASE64URL.decode(rawSecret);
        } catch (IllegalArgumentException e) {
            // 如果解码失败（说明它不是有效的Base64），则回退为将其视为普通的 UTF-8 文本。
            return rawSecret.getBytes(StandardCharsets.UTF_8);
        }
    }
}