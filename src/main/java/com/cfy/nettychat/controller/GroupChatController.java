package com.cfy.nettychat.controller;

import com.cfy.nettychat.dto.ApiResponse;
import com.cfy.nettychat.dto.GroupChatCommand;
import com.cfy.nettychat.dto.GroupHistoryResponse;
import com.cfy.nettychat.dto.GroupUnreadMessagesResponse;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import com.cfy.nettychat.model.GroupMessageDispatch;
import com.cfy.nettychat.netty.NioWebSocketHolder;
import com.cfy.nettychat.service.GroupChatService;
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

/**
 * 群聊消息相关 REST 接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/chat/group")
@RequiredArgsConstructor
public class GroupChatController {

    private final UserService userService;
    private final GroupChatService groupChatService;
    private final ObjectMapper objectMapper;

    /**
     * 发送群聊消息。
     */
    @PostMapping("/send")
    public ApiResponse<ChatMessage> sendGroupMessage(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                     @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                     @RequestBody GroupChatCommand command) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        GroupMessageDispatch dispatch = groupChatService.sendGroupMessage(user.getUsername(), command.getGroupId(), command.getContent());
        pushGroupMessage(dispatch);
        return ApiResponse.success("群聊消息发送成功", dispatch.getMessage());
    }

    /**
     * 查询群聊历史记录。
     */
    @GetMapping("/{groupId}/history")
    public ApiResponse<GroupHistoryResponse> loadGroupHistory(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                              @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                              @PathVariable Long groupId,
                                                              @RequestParam(value = "before", required = false) Long before,
                                                              @RequestParam(value = "limit", defaultValue = "50") int limit,
                                                              @RequestParam(value = "mode", required = false) String mode) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        ChatHistoryMode historyMode = ChatHistoryMode.fromNullableString(mode);
        GroupHistoryResponse history = groupChatService.fetchGroupHistory(user.getUsername(), groupId, before, limit, historyMode);
        return ApiResponse.success(history);
    }

    /**
     * 拉取群聊未读消息。
     */
    @GetMapping("/unread")
    public ApiResponse<GroupUnreadMessagesResponse> loadUnreadGroupMessages(@RequestHeader(value = "X-Auth-Token", required = false) String headerToken,
                                                                            @CookieValue(value = AuthTokenCookies.ACCESS_TOKEN_COOKIE, required = false) String cookieToken,
                                                                            @RequestParam(value = "groupId", required = false) Long groupId,
                                                                            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        String token = AuthTokenCookies.resolveToken(headerToken, cookieToken);
        UserEntity user = userService.requireUserByToken(token);
        GroupUnreadMessagesResponse response = groupChatService.fetchUnreadGroupMessages(user.getUsername(), groupId, limit);
        return ApiResponse.success(response);
    }

    private void pushGroupMessage(GroupMessageDispatch dispatch) {
        try {
            ChatMessage message = dispatch.getMessage();
            String payload = objectMapper.writeValueAsString(message);
            for (String member : dispatch.getRecipients()) {
                Channel channel = NioWebSocketHolder.getChannel(member);
                if (channel != null) {
                    channel.writeAndFlush(new TextWebSocketFrame(payload));
                }
            }
        } catch (JsonProcessingException ex) {
            log.warn("Failed to push group chat message via WebSocket", ex);
        }
    }
}
