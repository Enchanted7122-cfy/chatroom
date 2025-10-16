package com.cfy.nettychat.web;

import com.cfy.nettychat.security.jwt.JwtToken;
import com.cfy.nettychat.security.jwt.TokenPair;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;

/**
 * Utility for issuing and clearing auth-related cookies so that the browser can persist login status.
 */
public final class AuthTokenCookies {

    public static final String ACCESS_TOKEN_COOKIE = "accessToken";
    public static final String REFRESH_TOKEN_COOKIE = "refreshToken";

    private static final String COOKIE_PATH = "/";
    private static final String SAME_SITE = "Lax";

    private AuthTokenCookies() {
    }

    public static void writeLoginCookies(HttpServletResponse response, TokenPair tokenPair) {
        writeCookie(response, ACCESS_TOKEN_COOKIE, tokenPair.accessToken());
        writeCookie(response, REFRESH_TOKEN_COOKIE, tokenPair.refreshToken());
    }

    public static void clearAuthCookies(HttpServletResponse response) {
        expireCookie(response, ACCESS_TOKEN_COOKIE);
        expireCookie(response, REFRESH_TOKEN_COOKIE);
    }

    public static String resolveToken(String headerValue, String cookieValue) {
        if (StringUtils.hasText(headerValue)) {
            return headerValue;
        }
        if (StringUtils.hasText(cookieValue)) {
            return cookieValue;
        }
        return null;
    }

    private static void writeCookie(HttpServletResponse response, String name, JwtToken token) {
        Duration maxAge = durationUntil(token.expiresAt());
        ResponseCookie cookie = ResponseCookie.from(name, token.value())
                .path(COOKIE_PATH)
                .httpOnly(true)
                .secure(false)
                .sameSite(SAME_SITE)
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static void expireCookie(HttpServletResponse response, String name) {
        ResponseCookie cookie = ResponseCookie.from(name, "")
                .path(COOKIE_PATH)
                .httpOnly(true)
                .secure(false)
                .sameSite(SAME_SITE)
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static Duration durationUntil(Instant instant) {
        Instant now = Instant.now();
        if (instant.isBefore(now)) {
            return Duration.ZERO;
        }
        return Duration.between(now, instant);
    }
}

