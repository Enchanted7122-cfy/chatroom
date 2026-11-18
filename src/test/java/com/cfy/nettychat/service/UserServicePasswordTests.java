package com.cfy.nettychat.service;

import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.FriendRequestMapper;
import com.cfy.nettychat.mapper.FriendshipMapper;
import com.cfy.nettychat.mapper.UserMapper;
import com.cfy.nettychat.security.jwt.JwtToken;
import com.cfy.nettychat.security.jwt.JwtTokenType;
import com.cfy.nettychat.security.jwt.TokenPair;
import com.cfy.nettychat.security.service.JwtTokenService;
import com.cfy.nettychat.security.service.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class UserServicePasswordTests {

    private final UserMapper users = mock(UserMapper.class);
    private final JwtTokenService tokens = mock(JwtTokenService.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final UserService service = new UserService(users, mock(FriendRequestMapper.class),
            mock(FriendshipMapper.class), tokens, refreshTokens);

    @Test
    void registrationStoresBcryptHash() {
        UserEntity user = service.register(" alice ", " password123 ", "Alice");

        assertEquals("alice", user.getUsername());
        assertNotEquals(" password123 ", user.getPassword());
        assertTrue(new BCryptPasswordEncoder().matches(" password123 ", user.getPassword()));
        assertFalse(new BCryptPasswordEncoder().matches("password123", user.getPassword()));
        verify(users).insert(user);
    }

    @Test
    void loginChecksHashAndRejectsPlaintextRows() {
        UserEntity user = UserEntity.builder().username("alice")
                .password(new BCryptPasswordEncoder().encode("password123")).build();
        when(users.selectOne(any())).thenReturn(user);
        TokenPair pair = new TokenPair(
                new JwtToken("access", Instant.now().plusSeconds(60), "access-id", JwtTokenType.ACCESS),
                new JwtToken("refresh", Instant.now().plusSeconds(120), "refresh-id", JwtTokenType.REFRESH));
        when(tokens.issueTokenPair("alice")).thenReturn(pair);

        assertThrows(BusinessException.class, () -> service.login("alice", "wrong"));
        assertSame(pair, service.login("alice", "password123"));
        verify(refreshTokens).saveToken(eq("refresh-id"), eq("alice"), any());

        user.setPassword("password123");
        assertThrows(BusinessException.class, () -> service.login("alice", "password123"));
    }
}
