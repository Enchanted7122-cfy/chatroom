package com.cfy.nettychat.controller;

import com.cfy.nettychat.dto.ApiResponse;
import com.cfy.nettychat.dto.FriendRequestCommand;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.service.UserService;
import com.cfy.nettychat.web.AuthTokenCookies;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 好友相关接口
 */
@Slf4j
@RestController
@RequestMapping("/api/friends")
@RequiredArgsConstructor
public class FriendController {

    private final UserService userService;

    /**
     * 获取好友列表
     */
    @GetMapping("/list")
    public ApiResponse<List<Map<String, Object>>> listFriends(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                              @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("Listing friends for {}", user.getUsername());
        Set<String> friends = userService.listFriends(user.getUsername());
        List<Map<String, Object>> friendProfiles = friends.stream()
                .map(username -> {
                    UserEntity friend = userService.findByUsername(username);
                    return buildUserProfile(username, friend);
                })
                .collect(Collectors.toList());
        return ApiResponse.success(friendProfiles);
    }

    /**
     * 获取待处理的好友申请
     */
    @GetMapping("/pending")
    public ApiResponse<List<Map<String, Object>>> listPending(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                              @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("Listing pending friend requests for {}", user.getUsername());
        Set<String> pending = userService.listIncomingRequests(user.getUsername());
        List<Map<String, Object>> applicants = pending.stream()
                .map(username -> {
                    UserEntity applicant = userService.findByUsername(username);
                    return buildUserProfile(username, applicant);
                })
                .collect(Collectors.toList());
        return ApiResponse.success(applicants);
    }

    /**
     * 发送好友申请
     */
    @PostMapping("/request")
    public ApiResponse<Void> requestFriend(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                           @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                           @RequestBody FriendRequestCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} requesting friend {}", user.getUsername(), command.getTargetUsername());
        userService.requestFriend(user.getUsername(), command.getTargetUsername());
        return ApiResponse.successMessage("好友申请已发送");
    }

    /**
     * 同意好友申请
     */
    @PostMapping("/accept")
    public ApiResponse<Void> acceptFriend(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                          @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                          @RequestBody FriendRequestCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} accepting friend {}", user.getUsername(), command.getTargetUsername());
        userService.acceptFriend(user.getUsername(), command.getTargetUsername());
        return ApiResponse.successMessage("已添加为好友");
    }

    /**
     * 删除好友
     */
    @DeleteMapping("/delete")
    public ApiResponse<Void> deleteFriend(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                          @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                          @RequestBody FriendRequestCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} deleting friend {}", user.getUsername(), command.getTargetUsername());
        userService.deleteFriend(user.getUsername(), command.getTargetUsername());
        return ApiResponse.successMessage("已完成删除好友");
    }

    /**
     * 拒绝好友申请
     */
    @PostMapping("/reject")
    public ApiResponse<Void> rejectFriend(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                          @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                          @RequestBody FriendRequestCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} rejecting friend {}", user.getUsername(), command.getTargetUsername());
        userService.rejectFriend(user.getUsername(), command.getTargetUsername());
        return ApiResponse.successMessage("已拒绝好友申请");
    }


    private Map<String, Object> buildUserProfile(String username, UserEntity source) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("username", username);
        String nickname = username;
        if (source != null) {
            String candidate = source.getNickname();
            if (candidate != null && !candidate.trim().isEmpty()) {
                nickname = candidate;
            }
        }
        profile.put("nickname", nickname);
        return profile;
    }
}

