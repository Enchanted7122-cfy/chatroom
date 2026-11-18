package com.cfy.nettychat.netty;

import com.cfy.nettychat.dto.ChatHistoryResponse;
import com.cfy.nettychat.dto.UnreadMessagesResponse;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.model.ChatHistoryFrame;
import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import com.cfy.nettychat.model.ChatPayload;
import com.cfy.nettychat.model.GroupHistoryFrame;
import com.cfy.nettychat.model.GroupMessageDispatch;
import com.cfy.nettychat.service.GroupChatService;
import com.cfy.nettychat.service.UserChatService;
import com.cfy.nettychat.service.UserService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.AttributeKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Central Netty handler that authenticates handshake requests and routes chat messages.
 */
@Slf4j
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class ChatHandler extends SimpleChannelInboundHandler<TextWebSocketFrame> {

    private static final AttributeKey<String> USERNAME_KEY = AttributeKey.valueOf("username");
    private static final int DEFAULT_HISTORY_LIMIT = 50;
    private static final int MAX_HISTORY_LIMIT = 200;

    private final ObjectMapper objectMapper;
    private final UserService userService;
    private final UserChatService userChatService;
    private final GroupChatService groupChatService;

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
        log.debug("Handler added for channel {}", ctx.channel().id());
        super.handlerAdded(ctx);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        log.debug("Channel {} active from {}", ctx.channel().id(), ctx.channel().remoteAddress());
        super.channelActive(ctx);
    }

    /**
     * Listen for handshake completion and idle state events.
     */
    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete handshakeComplete) {
            handleHandshake(ctx, handshakeComplete);
            return;
        }
        if (evt instanceof IdleStateEvent idleStateEvent) {
            log.debug("Detected idle state event: {}", idleStateEvent);
        }
        super.userEventTriggered(ctx, evt);
    }

    /**
     * Clean up when connection closes.
     */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        Channel channel = ctx.channel();
        String username = channel.attr(USERNAME_KEY).get();
        log.info("User [{}] disconnected", username);
        NioWebSocketHolder.remove(channel);
    }

    /**
     * Dispatch incoming text frames.
     */
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame frame) throws Exception {
        Channel channel = ctx.channel();
        String username = channel.attr(USERNAME_KEY).get();
        if (!StringUtils.hasText(username)) {
            log.warn("Unauthenticated channel attempted to send a message, closing");
            ctx.close();
            return;
        }

        ChatPayload payload = parsePayload(frame.text());
        String type = StringUtils.hasText(payload.getType()) ? payload.getType().toLowerCase() : "";
        switch (type) {
            case "chat":
            case "private":
                handlePrivateMessage(username, payload, channel);
                break;
            case "history":
                handleHistoryRequest(username, payload, channel);
                break;
            case "group":
                handleGroupMessage(username, payload);
                break;
            case "ack":
                if ("chat".equals(payload.getMessageType())) {
                    userChatService.acknowledgeMessage(username, payload.getMessageId());
                } else if ("group".equals(payload.getMessageType())) {
                    groupChatService.acknowledgeMessage(username, payload.getMessageId());
                } else {
                    sendSystemMessage(channel, "确认消息类型无效");
                }
                break;
            default:
                sendSystemMessage(channel, "消息类型非法");
        }
    }

    /**
     * Harden against unexpected errors.
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("Unexpected error while processing WebSocket traffic", cause);
        NioWebSocketHolder.remove(ctx.channel());
        ctx.close();
    }

    /**
     * Handle completed WebSocket handshake by validating token and binding user.
     */
    private void handleHandshake(ChannelHandlerContext ctx, WebSocketServerProtocolHandler.HandshakeComplete event) {
        try {
            log.info("Handshake complete: channel={}, uri={}", ctx.channel().id(), event.requestUri());
            String token = extractToken(event.requestUri());
            UserEntity user = userService.requireUserByToken(token);

            Channel channel = ctx.channel();
            channel.attr(USERNAME_KEY).set(user.getUsername());
            NioWebSocketHolder.bind(user.getUsername(), channel);
            log.info("User [{}] established WebSocket connection", user.getUsername());

            ChatMessage welcome = new ChatMessage(
                    "system",
                    "system",
                    user.getUsername(),
                    "连接成功，开始聊天吧！",
                    System.currentTimeMillis()
            );
            sendMessage(channel, welcome);

            UnreadMessagesResponse unreadMessages = userChatService.fetchUnreadMessages(user.getUsername(), null, 200);
            if (unreadMessages.getTotal() > 0 && unreadMessages.getMessages() != null) {
                log.info("Delivering {} unread private messages to {}", unreadMessages.getTotal(), user.getUsername());
                for (ChatMessage offlineMessage : unreadMessages.getMessages()) {
                    sendMessage(channel, offlineMessage);
                }
            }

            UnreadMessagesResponse unreadGroupMessages = groupChatService.fetchUnreadGroupMessages(user.getUsername(), null, 200);
            if (unreadGroupMessages.getTotal() > 0 && unreadGroupMessages.getMessages() != null) {
                log.info("Delivering {} unread group messages to {}", unreadGroupMessages.getTotal(), user.getUsername());
                for (ChatMessage offlineGroupMessage : unreadGroupMessages.getMessages()) {
                    sendMessage(channel, offlineGroupMessage);
                }
            }
        } catch (BusinessException ex) {
            log.warn("Handshake authentication failed: {}", ex.getMessage());
            respondAndClose(ctx, ex.getMessage());
        } catch (JsonProcessingException ex) {
            log.error("Failed to send welcome message", ex);
            ctx.close();
        }
    }

    /**
     * Handle user-to-user private messages.
     */
    private void handlePrivateMessage(String fromUsername, ChatPayload payload, Channel senderChannel) throws JsonProcessingException {
        try {
            ChatMessage message = userChatService.sendPrivateMessage(fromUsername, payload.getTo(), payload.getContent());
            sendMessage(senderChannel, message);
            Channel targetChannel = NioWebSocketHolder.getChannel(message.getTo());
            if (targetChannel != null) {
                sendMessage(targetChannel, message);
            } else {
                sendSystemMessage(senderChannel, "对方已下线，消息已存为离线消息");
            }
        } catch (BusinessException ex) {
            sendSystemMessage(senderChannel, ex.getMessage());
        }
    }

    /**
     * Fetch ordered private chat history for a conversation and stream it back to the requester.
     */
    private void handleHistoryRequest(String requester, ChatPayload payload, Channel channel) throws JsonProcessingException {
        try {
            int limit = resolveHistoryLimit(payload.getLimit());
            ChatHistoryMode requestedMode = resolveHistoryMode(payload.getMode());
            Long before = payload.getBefore();

            Long groupId = payload.getGroupId();
            if (groupId != null && groupId > 0) {
                ChatHistoryResponse history = groupChatService.fetchGroupHistory(
                        requester,
                        groupId,
                        before,
                        limit,
                        requestedMode
                );
                GroupHistoryFrame frame = GroupHistoryFrame.builder()
                        .groupId(groupId)
                        .mode(history.getMode())
                        .messages(history.getMessages() != null ? history.getMessages() : Collections.emptyList())
                        .hasMore(history.isHasMore())
                        .nextCursor(history.getNextCursor())
                        .totalCount(history.getTotalCount())
                        .build();
                sendGroupHistoryFrame(channel, frame);
                return;
            }

            String friend = payload.getTo();
            if (!StringUtils.hasText(friend)) {
                sendSystemMessage(channel, "请先选择好友");
                return;
            }

            ChatHistoryResponse history = userChatService.fetchPrivateHistory(
                    requester,
                    friend,
                    before,
                    limit,
                    requestedMode
            );

            ChatHistoryFrame frame = ChatHistoryFrame.builder()
                    .friend(friend)
                    .mode(history.getMode())
                    .messages(history.getMessages() != null ? history.getMessages() : Collections.emptyList())
                    .hasMore(history.isHasMore())
                    .nextCursor(history.getNextCursor())
                    .totalCount(history.getTotalCount())
                    .build();
            sendHistoryFrame(channel, frame);
        } catch (BusinessException ex) {
            sendSystemMessage(channel, ex.getMessage());
        }
    }


    /**
     * Broadcast group messages to all online users and persist them.
     */
    private void handleGroupMessage(String fromUsername, ChatPayload payload) throws JsonProcessingException {
        Channel senderChannel = NioWebSocketHolder.getChannel(fromUsername);
        if (!StringUtils.hasText(payload.getContent())) {
            if (senderChannel != null) {
                sendSystemMessage(senderChannel, "消息格式存在问题");
            }
            return;
        }
        Long groupId = payload.getGroupId();
        if (groupId == null || groupId <= 0) {
            if (senderChannel != null) {
                sendSystemMessage(senderChannel, "请选择有效的群聊");
            }
            return;
        }
        try {
            GroupMessageDispatch dispatch = groupChatService.sendGroupMessage(fromUsername, groupId, payload.getContent());
            ChatMessage message = dispatch.getMessage();
            String textPayload = objectMapper.writeValueAsString(message);
            for (String member : dispatch.getRecipients()) {
                Channel memberChannel = NioWebSocketHolder.getChannel(member);
                if (memberChannel != null) {
                    memberChannel.writeAndFlush(new TextWebSocketFrame(textPayload));
                }
            }
        } catch (BusinessException ex) {
            if (senderChannel != null) {
                sendSystemMessage(senderChannel, ex.getMessage());
            }
        }
    }


    /**
     * Parse client JSON payload.
     */
    private ChatPayload parsePayload(String payloadText) throws JsonProcessingException {
        try {
            return objectMapper.readValue(payloadText, ChatPayload.class);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to parse inbound message: {}", payloadText, ex);
            throw ex;
        }
    }

    /**
     * Extract token from handshake URI.
     */
    private String extractToken(String requestUri) {
        try {
            URI uri = new URI(requestUri);
            String query = uri.getQuery();
            if (!StringUtils.hasText(query)) {
                throw new BusinessException("query字段不为空");
            }
            Map<String, String> params = parseQuery(query);
            String token = params.get("token");
            if (!StringUtils.hasText(token)) {
                throw new BusinessException("uri token不为空");
            }
            return token;
        } catch (URISyntaxException e) {
            throw new BusinessException("uri格式存在问题");
        }
    }

    /**
     * Parse query string into key-value pairs.
     */
    private Map<String, String> parseQuery(String query) {
        if (!StringUtils.hasText(query)) {
            return Collections.emptyMap();
        }
        return Stream.of(query.split("&"))
                .map(pair -> pair.split("=", 2))
                .filter(kv -> kv.length == 2 && StringUtils.hasText(kv[0]))
                .collect(Collectors.toMap(
                        kv -> decode(kv[0]),
                        kv -> decode(kv[1])
                ));
    }

    private String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private void sendSystemMessage(Channel channel, String content) throws JsonProcessingException {
        ChatMessage message = new ChatMessage(
                "system",
                "system",
                channel.attr(USERNAME_KEY).get(),
                content,
                System.currentTimeMillis()
        );
        sendMessage(channel, message);
    }

    private void sendMessage(Channel channel, ChatMessage message) throws JsonProcessingException {
        String text = objectMapper.writeValueAsString(message);
        channel.writeAndFlush(new TextWebSocketFrame(text));
    }


    private void sendHistoryFrame(Channel channel, ChatHistoryFrame frame) throws JsonProcessingException {
        String text = objectMapper.writeValueAsString(frame);
        channel.writeAndFlush(new TextWebSocketFrame(text));
    }

    private void sendGroupHistoryFrame(Channel channel, GroupHistoryFrame frame) throws JsonProcessingException {
        String text = objectMapper.writeValueAsString(frame);
        channel.writeAndFlush(new TextWebSocketFrame(text));
    }


    private void respondAndClose(ChannelHandlerContext ctx, String reason) {
        try {
            ChatMessage message = new ChatMessage(
                    "system",
                    "system",
                    null,
                    reason,
                    System.currentTimeMillis()
            );
            ctx.channel().writeAndFlush(new TextWebSocketFrame(objectMapper.writeValueAsString(message)));
        } catch (JsonProcessingException e) {
            log.error("Failed to send closing message", e);
        } finally {
            ctx.close();
        }
    }

    private int resolveHistoryLimit(Integer requestedLimit) {
        if (requestedLimit == null) {
            return DEFAULT_HISTORY_LIMIT;
        }
        int sanitized = Math.max(requestedLimit, 1);
        return Math.min(sanitized, MAX_HISTORY_LIMIT);
    }

    private ChatHistoryMode resolveHistoryMode(String modeText) {
        if (!StringUtils.hasText(modeText)) {
            return ChatHistoryMode.ALL;
        }
        return ChatHistoryMode.fromNullableString(modeText);
    }
}


