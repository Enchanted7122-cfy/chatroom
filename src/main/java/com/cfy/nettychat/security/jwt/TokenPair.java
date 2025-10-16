package com.cfy.nettychat.security.jwt;

/**
 * 绑定access和refresh.
 */
public record TokenPair(JwtToken accessToken, JwtToken refreshToken) {

    public TokenPair {
        if (accessToken == null) {
            throw new IllegalArgumentException("Access token must not be null");
        }
        if (refreshToken == null) {
            throw new IllegalArgumentException("Refresh token must not be null");
        }
    }
}
