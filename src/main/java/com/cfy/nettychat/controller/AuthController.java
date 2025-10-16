package com.cfy.nettychat.controller;

import com.cfy.nettychat.dto.ApiResponse;
import com.cfy.nettychat.dto.LoginRequest;
import com.cfy.nettychat.dto.RefreshTokenRequest;
import com.cfy.nettychat.dto.RegisterRequest;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.security.jwt.TokenPair;
import com.cfy.nettychat.service.UserService;
import com.cfy.nettychat.web.AuthTokenCookies;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 登录注册相关接口
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    /**
     * 用户注册
     */
    @PostMapping("/register")
    public ApiResponse<Map<String, Object>> register(@RequestBody RegisterRequest request) {
        log.info("Processing register request for {}", request.getUsername());
        UserEntity user = userService.register(request.getUsername(), request.getPassword(), request.getNickname());
        return ApiResponse.success("注册成功", buildBasicProfile(user));
    }

    /**
     * 用户登录
     */
    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody LoginRequest request,
                                                  HttpServletResponse response) {
        log.info("Processing login request for {}", request.getUsername());
        TokenPair tokenPair = userService.login(request.getUsername(), request.getPassword());
        UserEntity user = userService.requireUserByToken(tokenPair.accessToken().value());
        AuthTokenCookies.writeLoginCookies(response, tokenPair);
        return ApiResponse.success("登录成功", buildTokenPayload(tokenPair, user));
    }

    /**
     * 刷新访问令牌
     */
    @PostMapping("/refresh")
    public ApiResponse<Map<String, Object>> refresh(@RequestBody(required = false) RefreshTokenRequest request,
                                                    @CookieValue(value = AuthTokenCookies.REFRESH_TOKEN_COOKIE, required = false) String refreshTokenCookie,
                                                    HttpServletResponse response) {
        String refreshToken = AuthTokenCookies.resolveToken(request != null ? request.getRefreshToken() : null, refreshTokenCookie);
        log.info("Refreshing access token");
        TokenPair tokenPair = userService.refreshTokens(refreshToken);
        UserEntity user = userService.requireUserByToken(tokenPair.accessToken().value());
        AuthTokenCookies.writeLoginCookies(response, tokenPair);
        return ApiResponse.success("刷新成功", buildTokenPayload(tokenPair, user));
    }

    /**
     * 查询当前用户信息
     */
    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(@RequestHeader(value = "X-Auth-Token", required = false) String tokenHeader,
                                               @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String tokenCookie) {
        String token = AuthTokenCookies.resolveToken(tokenHeader, tokenCookie);
        log.debug("Fetching user profile by token {}", token);
        UserEntity user = userService.requireUserByToken(token);
        return ApiResponse.success(buildBasicProfile(user));
    }

    /**
     * 注销登录状态
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestHeader(value = "X-Auth-Token", required = false) String accessTokenHeader,
                                    @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String accessTokenCookie,
                                    @RequestHeader(value = "X-Refresh-Token", required = false) String refreshTokenHeader,
                                    @CookieValue(value = AuthTokenCookies.REFRESH_TOKEN_COOKIE, required = false) String refreshTokenCookie,
                                    HttpServletResponse response) {
        String accessToken = AuthTokenCookies.resolveToken(accessTokenHeader, accessTokenCookie);
        String refreshToken = AuthTokenCookies.resolveToken(refreshTokenHeader, refreshTokenCookie);
        log.info("Processing logout for token {}", accessToken);
        userService.logout(accessToken, refreshToken);
        AuthTokenCookies.clearAuthCookies(response);
        return ApiResponse.successMessage("已退出登录");
    }

    private Map<String, Object> buildTokenPayload(TokenPair tokenPair, UserEntity user) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("accessToken", tokenPair.accessToken().value());
        payload.put("accessTokenExpiresAt", tokenPair.accessToken().expiresAt().toString());
        payload.put("refreshToken", tokenPair.refreshToken().value());
        payload.put("refreshTokenExpiresAt", tokenPair.refreshToken().expiresAt().toString());
        payload.putAll(buildBasicProfile(user));
        return payload;
    }

    private Map<String, Object> buildBasicProfile(UserEntity user) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("username", user.getUsername());
        String nickname = user.getNickname();
        if (nickname == null || nickname.trim().isEmpty()) {
            nickname = user.getUsername();
        }
        profile.put("nickname", nickname);
        return profile;
    }
}

