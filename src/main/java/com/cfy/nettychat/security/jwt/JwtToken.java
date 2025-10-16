package com.cfy.nettychat.security.jwt;

import java.time.Instant;

/**
 * Holder for issued JWT token value and related metadata.
 */
public record JwtToken(String value,
                       Instant expiresAt,
                       String tokenId,
                       JwtTokenType type) {

    public JwtToken {
        if (type == null) {
            throw new IllegalArgumentException("Token不允许为空");
        }
    }
}
