package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cfy.nettychat.entity.FriendRequestEntity;
import com.cfy.nettychat.entity.FriendshipEntity;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.FriendRequestMapper;
import com.cfy.nettychat.mapper.FriendshipMapper;
import com.cfy.nettychat.mapper.UserMapper;
import com.cfy.nettychat.security.jwt.JwtTokenClaims;
import com.cfy.nettychat.security.service.JwtTokenService;
import com.cfy.nettychat.security.jwt.TokenPair;
import com.cfy.nettychat.security.service.RefreshTokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户及好友业务逻辑，通过数据库存储进行持久化
 **/
@Slf4j
@Service
public class UserService {

    private static final PasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    private final UserMapper userMapper;
    private final FriendRequestMapper friendRequestMapper;
    private final FriendshipMapper friendshipMapper;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;

    public UserService(UserMapper userMapper,
                       FriendRequestMapper friendRequestMapper,
                       FriendshipMapper friendshipMapper,
                       JwtTokenService jwtTokenService,
                       RefreshTokenService refreshTokenService) {
        this.userMapper = userMapper;
        this.friendRequestMapper = friendRequestMapper;
        this.friendshipMapper = friendshipMapper;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * 注册新用户
     **/
    @Transactional
    public UserEntity register(String username, String password, String nickname) {
        validateUsernameAndPassword(username, password);
        String normalizedUsername = normalize(username);
        String normalizedNickname = StringUtils.hasText(nickname) ? nickname.trim() : normalizedUsername;
        if (userExists(normalizedUsername)) {
            log.warn("Attempt to register existing username {}", normalizedUsername);
            throw new BusinessException("用户名已被注册");
        }
        log.info("Registering user {}", normalizedUsername);
        UserEntity entity = UserEntity.builder()
                .username(normalizedUsername)
                .password(PASSWORD_ENCODER.encode(password))
                .nickname(normalizedNickname)
                .build();
        userMapper.insert(entity);
        log.info("User {} registered successfully (id={})", normalizedUsername, entity.getId());
        return entity;
    }

    /**
     * 用户登录，返回token
     **/
    public TokenPair login(String username, String password) {
        validateUsernameAndPassword(username, password);
        String normalizedUsername = normalize(username);
        log.info("User {} attempting login", normalizedUsername);
        UserEntity user = findByUsername(normalizedUsername);
        if (user == null || !PASSWORD_ENCODER.matches(password, user.getPassword())) {
            log.warn("User {} login failed due to invalid credentials", normalizedUsername);
            throw new BusinessException("用户名或密码错误");
        }
        TokenPair tokenPair = jwtTokenService.issueTokenPair(normalizedUsername);
        refreshTokenService.saveToken(tokenPair.refreshToken().tokenId(), normalizedUsername, tokenPair.refreshToken().expiresAt());
        log.info("User {} login successful", normalizedUsername);
        return tokenPair;
    }

    /**
     * token过期了刷新
     */
    public TokenPair refreshTokens(String refreshTokenValue) {
        JwtTokenClaims claims = jwtTokenService.parseRefreshToken(refreshTokenValue);
        if (!StringUtils.hasText(claims.tokenId())) {
            throw new BusinessException("刷新凭证无效，请重新登录");
        }
        String storedUsername = refreshTokenService.requireActiveTokenOwner(claims.tokenId());
        if (!storedUsername.equals(claims.username())) {
            throw new BusinessException("刷新凭证无效，请重新登录");
        }
        ensureUserExists(claims.username());
        refreshTokenService.removeByTokenId(claims.tokenId());
        TokenPair tokenPair = jwtTokenService.issueTokenPair(claims.username());
        refreshTokenService.saveToken(tokenPair.refreshToken().tokenId(), claims.username(), tokenPair.refreshToken().expiresAt());
        return tokenPair;
    }

    /**
     * 根据 token 获取用户，没有则抛出异常
     **/
    public UserEntity requireUserByToken(String token) {
        JwtTokenClaims claims = jwtTokenService.parseAccessToken(token);
        UserEntity user = findByUsername(claims.username());
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        return user;
    }

    /**
     * 根据用户名获取用户。若不存在返回null
     **/
    public UserEntity findByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return null;
        }
        return userMapper.selectOne(Wrappers.<UserEntity>lambdaQuery()
                .eq(UserEntity::getUsername, username.trim()));
    }

    /**
     * 判断两个用户是否已经是好友
     **/
    public boolean areFriends(String userA, String userB) {
        if (!StringUtils.hasText(userA) || !StringUtils.hasText(userB)) {
            return false;
        }
        String normalizedA = normalize(userA);
        String normalizedB = normalize(userB);
        return friendshipExists(normalizedA, normalizedB);
    }

    /**
     * 发起好友申请
     **/
    @Transactional
    public void requestFriend(String fromUsername, String toUsername) {
        String normalizedFrom = normalize(fromUsername);
        String normalizedTarget = normalizeTarget(toUsername);
        if (normalizedFrom.equals(normalizedTarget)) {
            log.warn("User {} attempted to add themselves as a friend", normalizedFrom);
            throw new BusinessException("不能添加自己为好友");
        }
        ensureUserExists(normalizedFrom);
        ensureTargetUserExists(normalizedTarget);
        if (friendshipExists(normalizedFrom, normalizedTarget)) {
            log.warn("User {} attempted to add existing friend {}", normalizedFrom, normalizedTarget);
            throw new BusinessException("对方已经是你的好友");
        }
        if (friendRequestExists(normalizedFrom, normalizedTarget)) {
            log.warn("Duplicate friend request from {} to {}", normalizedFrom, normalizedTarget);
            throw new BusinessException("已发送过好友申请，请等待对方处理");
        }
        if (friendRequestExists(normalizedTarget, normalizedFrom)) {
            log.warn("Friend request already exists from {} to {}", normalizedTarget, normalizedFrom);
            throw new BusinessException("对方已向你发起申请，请直接同意");
        }
        FriendRequestEntity entity = FriendRequestEntity.builder()
                .fromUsername(normalizedFrom)
                .toUsername(normalizedTarget)
                .createdAt(LocalDateTime.now())
                .build();
        friendRequestMapper.insert(entity);
        log.info("Friend request created: {} -> {}", normalizedFrom, normalizedTarget);
    }

    /**
     * 同意好友申请
     **/
    @Transactional
    public void acceptFriend(String username, String requester) {
        String normalizedUsername = normalize(username);
        String normalizedRequester = normalizeTarget(requester);
        ensureUserExists(normalizedUsername);
        ensureTargetUserExists(normalizedRequester);
        FriendRequestEntity request = friendRequestMapper.selectOne(Wrappers.<FriendRequestEntity>lambdaQuery()
                .eq(FriendRequestEntity::getFromUsername, normalizedRequester)
                .eq(FriendRequestEntity::getToUsername, normalizedUsername));
        if (request == null) {
            throw new BusinessException("未找到该好友申请");
        }
        friendRequestMapper.deleteById(request.getId());
        createFriendshipIfAbsent(normalizedUsername, normalizedRequester);
        createFriendshipIfAbsent(normalizedRequester, normalizedUsername);
        log.info("User {} accepted friend request from {}", normalizedUsername, normalizedRequester);
    }

    /**
     * 删除好友
     */
    @Transactional
    public void deleteFriend(String username, String targetUsername) {
        String normalizedUsername = normalize(username);
        String normalizedTarget = normalizeTarget(targetUsername);
        ensureUserExists(normalizedUsername);
        ensureTargetUserExists(normalizedTarget);
        if (normalizedUsername.equals(normalizedTarget)) {
            throw new BusinessException("不能删除自己");
        }
        int deletedForward = friendshipMapper.delete(Wrappers.<FriendshipEntity>lambdaQuery()
                .eq(FriendshipEntity::getOwnerUsername, normalizedUsername)
                .eq(FriendshipEntity::getFriendUsername, normalizedTarget));
        int deletedReverse = friendshipMapper.delete(Wrappers.<FriendshipEntity>lambdaQuery()
                .eq(FriendshipEntity::getOwnerUsername, normalizedTarget)
                .eq(FriendshipEntity::getFriendUsername, normalizedUsername));
        friendRequestMapper.delete(Wrappers.<FriendRequestEntity>lambdaQuery()
                .eq(FriendRequestEntity::getFromUsername, normalizedUsername)
                .eq(FriendRequestEntity::getToUsername, normalizedTarget));
        friendRequestMapper.delete(Wrappers.<FriendRequestEntity>lambdaQuery()
                .eq(FriendRequestEntity::getFromUsername, normalizedTarget)
                .eq(FriendRequestEntity::getToUsername, normalizedUsername));
        if (deletedForward + deletedReverse == 0) {
            log.warn("User {} attempted to delete non-existing friendship with {}", normalizedUsername, normalizedTarget);
            throw new BusinessException("双方尚未建立好友关系");
        }
        log.info("User {} deleted friendship with {} (forward={}, reverse={})",
                normalizedUsername, normalizedTarget, deletedForward, deletedReverse);
    }

    /**
     * 拒绝好友申请
     **/
    @Transactional
    public void rejectFriend(String username, String requester) {
        String normalizedUsername = normalize(username);
        String normalizedRequester = normalizeTarget(requester);
        ensureUserExists(normalizedUsername);
        ensureTargetUserExists(normalizedRequester);
        int deleted = friendRequestMapper.delete(Wrappers.<FriendRequestEntity>lambdaQuery()
                .eq(FriendRequestEntity::getFromUsername, normalizedRequester)
                .eq(FriendRequestEntity::getToUsername, normalizedUsername));
        log.info("User {} rejected friend request from {} (deleted={})", normalizedUsername, normalizedRequester, deleted);
    }

    /**
     * 获取好友列表
     **/
    public Set<String> listFriends(String username) {
        String normalizedUsername = normalize(username);
        ensureUserExists(normalizedUsername);
        Set<String> friends = friendshipMapper.selectList(Wrappers.<FriendshipEntity>lambdaQuery()
                        .eq(FriendshipEntity::getOwnerUsername, normalizedUsername))
                .stream()
                .map(FriendshipEntity::getFriendUsername)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        log.debug("User {} has {} friends", normalizedUsername, friends.size());
        return friends;
    }

    /**
     * 获取收到的好友申请列表
     **/
    public Set<String> listIncomingRequests(String username) {
        String normalizedUsername = normalize(username);
        ensureUserExists(normalizedUsername);
        Set<String> requests = friendRequestMapper.selectList(Wrappers.<FriendRequestEntity>lambdaQuery()
                        .eq(FriendRequestEntity::getToUsername, normalizedUsername))
                .stream()
                .map(FriendRequestEntity::getFromUsername)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        log.debug("User {} has {} incoming friend requests", normalizedUsername, requests.size());
        return requests;
    }

    /**
     * 注销 token
     **/
    public void logout(String accessToken, String refreshToken) {
        String username = null;
        boolean hasSpecificRefreshToken = false;
        if (StringUtils.hasText(accessToken)) {
            try {
                username = jwtTokenService.parseAccessToken(accessToken).username();
            } catch (BusinessException ex) {
                log.debug("Invalid access token provided during logout: {}", ex.getMessage());
            }
        }
        if (StringUtils.hasText(refreshToken)) {
            try {
                JwtTokenClaims refreshClaims = jwtTokenService.parseRefreshToken(refreshToken);
                refreshTokenService.removeByTokenId(refreshClaims.tokenId());
                hasSpecificRefreshToken = true;
                if (username == null) {
                    username = refreshClaims.username();
                }
            } catch (BusinessException ex) {
                log.debug("Invalid refresh token provided during logout: {}", ex.getMessage());
            }
        }
        if (username != null) {
            if (!hasSpecificRefreshToken) {
                refreshTokenService.removeByUsername(username);
            }
            log.info("User {} logged out", username);
        } else {
            log.debug("Logout called without valid tokens");
        }
    }

    private void validateUsernameAndPassword(String username, String password) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new BusinessException("用户名和密码不能为空");
        }
    }

    private String normalize(String text) {
        if (text == null) {
            throw new BusinessException("用户名不能为空");
        }
        return text.trim();
    }

    private String normalizeTarget(String username) {
        if (!StringUtils.hasText(username)) {
            throw new BusinessException("目标用户名不能为空");
        }
        return username.trim();
    }

    private boolean userExists(String username) {
        return userMapper.selectCount(Wrappers.<UserEntity>lambdaQuery()
                .eq(UserEntity::getUsername, username)) > 0;
    }

    private void ensureUserExists(String username) {
        if (!userExists(username)) {
            throw new BusinessException("用户不存在");
        }
    }

    private void ensureTargetUserExists(String username) {
        if (!userExists(username)) {
            throw new BusinessException("目标用户不存在");
        }
    }

    private boolean friendshipExists(String ownerUsername, String friendUsername) {
        return friendshipMapper.selectCount(Wrappers.<FriendshipEntity>lambdaQuery()
                .eq(FriendshipEntity::getOwnerUsername, ownerUsername)
                .eq(FriendshipEntity::getFriendUsername, friendUsername)) > 0;
    }

    private boolean friendRequestExists(String fromUsername, String toUsername) {
        return friendRequestMapper.selectCount(Wrappers.<FriendRequestEntity>lambdaQuery()
                .eq(FriendRequestEntity::getFromUsername, fromUsername)
                .eq(FriendRequestEntity::getToUsername, toUsername)) > 0;
    }

    private void createFriendshipIfAbsent(String ownerUsername, String friendUsername) {
        if (friendshipExists(ownerUsername, friendUsername)) {
            return;
        }
        log.debug("Creating friendship relation {} -> {}", ownerUsername, friendUsername);
        FriendshipEntity entity = FriendshipEntity.builder()
                .ownerUsername(ownerUsername)
                .friendUsername(friendUsername)
                .build();
        friendshipMapper.insert(entity);
    }

}

