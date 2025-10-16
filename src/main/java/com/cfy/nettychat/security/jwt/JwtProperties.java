package com.cfy.nettychat.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * JWT相关的配置.
 */
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /**
     * Shared secret for HMAC signing.
     */
    private String secret = "chat-cfy-project";

    /**
     * Token issuer value recorded in claims.
     */
    private String issuer = "netty-chat";

    /**
     * Time-to-live for access tokens.
     */
    private Duration accessTokenTtl = Duration.ofMinutes(30);

    /**
     * Time-to-live for refresh tokens.
     */
    private Duration refreshTokenTtl = Duration.ofDays(7);

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public Duration getAccessTokenTtl() {
        return accessTokenTtl;
    }

    public void setAccessTokenTtl(Duration accessTokenTtl) {
        this.accessTokenTtl = accessTokenTtl;
    }

    public Duration getRefreshTokenTtl() {
        return refreshTokenTtl;
    }

    public void setRefreshTokenTtl(Duration refreshTokenTtl) {
        this.refreshTokenTtl = refreshTokenTtl;
    }
}
