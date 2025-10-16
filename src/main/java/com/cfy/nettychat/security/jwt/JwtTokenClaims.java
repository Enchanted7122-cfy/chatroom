package com.cfy.nettychat.security.jwt;

import java.time.Instant;

/**
 * Extracted claims from a verified JWT.
 */
public record JwtTokenClaims(String username,
                             Instant issuedAt,
                             Instant expiresAt,
                             String tokenId,
                             JwtTokenType type) {
}
