package com.cfy.nettychat.controller;

import com.cfy.nettychat.dto.ApiResponse;
import com.cfy.nettychat.dto.PrivateChatCommand;
import com.cfy.nettychat.dto.PrivateHistoryResponse;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.dto.UnreadMessagesResponse;
import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import com.cfy.nettychat.netty.NioWebSocketHolder;
import com.cfy.nettychat.service.UserChatService;
import com.cfy.nettychat.service.UserService;
import com.cfy.nettychat.web.AuthTokenCookies;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户聊天 REST 接口
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class UserChatController {

    private final UserService userService;
    private final UserChatService userChatService;
    private final ObjectMapper objectMapper;

    /**
     * 发送好友私聊消息
     */
    @PostMapping("/private/send")
    public ApiResponse<ChatMessage> sendPrivateChat(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                    @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                    @RequestBody PrivateChatCommand command) {
        log.info("User send private chat command: {}", command);
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} sending private chat to {}", user.getUsername(), command.getTargetUsername());
        ChatMessage message = userChatService.sendPrivateMessage(
                user.getUsername(),
                command.getTargetUsername(),
                command.getContent()
        );
        pushToWebSocketPeers(message);
        return ApiResponse.success("发送成功", message);
    }

    /**
     * 拉取当前用户的未读私聊消息。
     */
    @GetMapping("/private/unread")
    public ApiResponse<UnreadMessagesResponse> loadUnreadPrivateMessages(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                         @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                                         @RequestParam(value = "friend", required = false) String friendUsername,
                                                                         @RequestParam(value = "limit", defaultValue = "50") int limit) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} fetching unread private messages, friend filter: {}", user.getUsername(), friendUsername);
        UnreadMessagesResponse unreadMessages = userChatService.fetchUnreadMessages(
                user.getUsername(),
                friendUsername,
                limit
        );
        return ApiResponse.success(unreadMessages);
    }

    /**
     * 查询好友私聊历史
     */
    @GetMapping("/private/{friendUsername}")
    public ApiResponse<PrivateHistoryResponse> loadPrivateHistory(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                  @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                                  @PathVariable String friendUsername,
                                                                  @RequestParam(value = "before", required = false) Long before,
                                                                  @RequestParam(value = "limit", defaultValue = "50") int limit,
                                                                  @RequestParam(value = "mode", required = false) String mode) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} loading chat history with {}", user.getUsername(), friendUsername);
        ChatHistoryMode historyMode = ChatHistoryMode.fromNullableString(mode);
        PrivateHistoryResponse history = userChatService.fetchPrivateHistory(
                user.getUsername(),
                friendUsername,
                before,
                limit,
                historyMode
        );
        return ApiResponse.success(history);
    }

    /**
     * 查询好友完整的聊天记录（按时间升序返回）。
     */
    @GetMapping("/private/{friendUsername}/all")
    public ApiResponse<List<ChatMessage>> loadFullPrivateHistory(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                 @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                                 @PathVariable String friendUsername) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        log.info("User {} loading FULL chat history with {}", user.getUsername(), friendUsername);
        List<ChatMessage> messages = userChatService.fetchEntireConversation(user.getUsername(), friendUsername);
        return ApiResponse.success(messages);
    }

    private void pushToWebSocketPeers(ChatMessage message) {
        try {
            String payload = objectMapper.writeValueAsString(message);
            Channel senderChannel = NioWebSocketHolder.getChannel(message.getFrom());
            if (senderChannel != null) {
                senderChannel.writeAndFlush(new TextWebSocketFrame(payload));
            }
            Channel targetChannel = NioWebSocketHolder.getChannel(message.getTo());
            if (targetChannel != null && targetChannel != senderChannel) {
                targetChannel.writeAndFlush(new TextWebSocketFrame(payload));
            }
        } catch (JsonProcessingException ex) {
            log.warn("Failed to push private chat message via WebSocket", ex);
        }
    }
}
