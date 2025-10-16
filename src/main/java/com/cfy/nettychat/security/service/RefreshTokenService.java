package com.cfy.nettychat.security.service;

import com.cfy.nettychat.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Redis-based persistence helper for refresh tokens.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final String REFRESH_TOKEN_KEY_PREFIX = "auth:refresh:token:";
    private static final String USER_REFRESH_KEY_PREFIX = "auth:refresh:user:";

    private final StringRedisTemplate redisTemplate;

    public void saveToken(String tokenId, String username, Instant expiresAt) {
        if (!StringUtils.hasText(tokenId) || !StringUtils.hasText(username) || expiresAt == null) {
            throw new IllegalArgumentException("Refresh token arguments must not be null");
        }
        Instant now = Instant.now();
        if (expiresAt.isBefore(now)) {
            throw new IllegalArgumentException("Refresh token expiration must be in the future");
        }
        Duration ttl = Duration.between(now, expiresAt);
        if (ttl.isZero()) {
            ttl = Duration.ofSeconds(1);
        }
        String tokenKey = tokenKey(tokenId);
        redisTemplate.opsForValue().set(tokenKey, username, ttl);
        String userKey = userTokensKey(username);
        redisTemplate.opsForSet().add(userKey, tokenId);
        alignUserKeyTtl(userKey, ttl);
        log.debug("Stored refresh token {} for {}", tokenId, username);
    }

    public String requireActiveTokenOwner(String tokenId) {
        if (!StringUtils.hasText(tokenId)) {
            throw new BusinessException("刷新凭证无效，请重新登录");
        }
        String username = redisTemplate.opsForValue().get(tokenKey(tokenId));
        if (!StringUtils.hasText(username)) {
            throw new BusinessException("刷新凭证无效，请重新登录");
        }
        return username;
    }

    public void removeByTokenId(String tokenId) {
        if (!StringUtils.hasText(tokenId)) {
            return;
        }
        String tokenKey = tokenKey(tokenId);
        String username = redisTemplate.opsForValue().get(tokenKey);
        redisTemplate.delete(tokenKey);
        if (StringUtils.hasText(username)) {
            redisTemplate.opsForSet().remove(userTokensKey(username), tokenId);
        }
        log.debug("Removed refresh token {}", tokenId);
    }

    public void removeByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return;
        }
        String userKey = userTokensKey(username);
        Set<String> tokenIds = redisTemplate.opsForSet().members(userKey);
        if (tokenIds != null && !tokenIds.isEmpty()) {
            for (String tokenId : tokenIds) {
                redisTemplate.delete(tokenKey(tokenId));
            }
        }
        redisTemplate.delete(userKey);
        log.debug("Removed refresh tokens for {}", username);
    }

    private void alignUserKeyTtl(String userKey, Duration candidateTtl) {
        Long existingTtlSeconds = redisTemplate.getExpire(userKey);
        long candidateSeconds = Math.max(candidateTtl.getSeconds(), 1);
        if (existingTtlSeconds == null || existingTtlSeconds < candidateSeconds) {
            redisTemplate.expire(userKey, Duration.ofSeconds(candidateSeconds));
        }
    }

    private String tokenKey(String tokenId) {
        return REFRESH_TOKEN_KEY_PREFIX + tokenId;
    }

    private String userTokensKey(String username) {
        return USER_REFRESH_KEY_PREFIX + username;
    }
}
