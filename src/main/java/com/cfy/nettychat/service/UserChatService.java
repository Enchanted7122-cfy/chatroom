package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cfy.nettychat.dto.ChatHistoryResponse;
import com.cfy.nettychat.dto.UnreadMessagesResponse;
import com.cfy.nettychat.entity.ChatMessageEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.ChatMessageMapper;
import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 用户聊天业务逻辑：校验好友关系、发送私聊消息以及查询历史记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserChatService {

    private static final int MAX_HISTORY_LIMIT = 200;
    private static final long RECENT_WINDOW_MILLIS = TimeUnit.DAYS.toMillis(1);

    private final UserService userService;
    private final ChatMessageService chatMessageService;
    private final ChatMessageMapper chatMessageMapper;
    private final HistoryCursorService historyCursorService;

    /**
     * 发送私聊消息并持久化到数据库。
     */
    public ChatMessage sendPrivateMessage(String senderUsername,
                                          String targetUsername,
                                          String rawContent) {
        String sender = normalizeUsername(senderUsername, "发送者不能为空");
        String target = normalizeUsername(targetUsername, "请选择聊天对象");
        if (sender.equals(target)) {
            throw new BusinessException("不能给自己发送消息");
        }

        String content = normalizeContent(rawContent);
        ensureFriendship(sender, target);

        long timestamp = System.currentTimeMillis();
        ChatMessageEntity entity = chatMessageService.recordMessage("private", sender, target, null, content, timestamp);
        log.debug("User {} sent private message to {}", sender, target);
        ChatMessage message = new ChatMessage("chat", sender, target, content, timestamp);
        message.setMessageId(entity.getId());
        return message;
    }

    /**
     * 查询好友私聊记录。默认优先返回 24 小时内的消息，同时附带是否还有更久历史的标记。
     */
    public ChatHistoryResponse fetchPrivateHistory(String requester,
                                                      String friend,
                                                      Long before,
                                                      int limit,
                                                      ChatHistoryMode requestedMode) {
        String normalizedRequester = normalizeUsername(requester, "用户名为空");
        String normalizedFriend = normalizeUsername(friend, "好友不能为空");
        ensureFriendship(normalizedRequester, normalizedFriend);
        ChatMessageEntity cursor = historyCursorService.resolveCursor(before, baseConversationQuery(normalizedRequester, normalizedFriend));

        int pageSize = Math.min(Math.max(limit, 1), MAX_HISTORY_LIMIT);
        ChatHistoryMode mode = requestedMode != null ? requestedMode : ChatHistoryMode.RECENT;

        long totalCount = countConversationMessages(normalizedRequester, normalizedFriend);
        if (totalCount == 0) {
            return ChatHistoryResponse.builder()
                    .mode(mode)
                    .messages(Collections.emptyList())
                    .hasMore(false)
                    .nextCursor(null)
                    .totalCount(0L)
                    .build();
        }

        List<ChatMessage> messages;
        boolean hasMore;
        ChatHistoryMode effectiveMode = mode;

        if (mode == ChatHistoryMode.ALL || totalCount <= pageSize) {
            List<ChatMessageEntity> entities = loadLatestMessages(normalizedRequester, normalizedFriend, cursor, pageSize);
            messages = toChatMessages(entities);
            hasMore = hasMoreAllMode(normalizedRequester, normalizedFriend, cursor, entities, totalCount);
            effectiveMode = ChatHistoryMode.ALL;
        } else {
            long windowStart = resolveRecentWindowStart(cursor);
            List<ChatMessageEntity> recentEntities = loadRecentMessages(normalizedRequester, normalizedFriend, cursor, pageSize, windowStart);
            if (recentEntities.isEmpty()) {
                List<ChatMessageEntity> fallback = loadLatestMessages(normalizedRequester, normalizedFriend, cursor, pageSize);
                messages = toChatMessages(fallback);
                hasMore = hasMoreAllMode(normalizedRequester, normalizedFriend, cursor, fallback, totalCount);
                effectiveMode = ChatHistoryMode.ALL;
            } else {
                messages = toChatMessages(recentEntities);
                long recentCount = countRecentMessages(normalizedRequester, normalizedFriend, cursor, windowStart);
                boolean truncatedRecent = recentCount > recentEntities.size();
                boolean hasOlder = hasOlderThanRecentWindow(normalizedRequester, normalizedFriend, cursor, recentEntities, windowStart, totalCount, recentCount);
                hasMore = truncatedRecent || hasOlder;
            }
        }

        Long nextCursor = messages.isEmpty() ? null : messages.get(0).getMessageId();
        return ChatHistoryResponse.builder()
                .mode(effectiveMode)
                .messages(messages)
                .hasMore(hasMore)
                .nextCursor(nextCursor)
                .totalCount(totalCount)
                .build();
    }

    /**
     * 拉取未读私聊消息；客户端确认后才标记已读。
     */
    public UnreadMessagesResponse fetchUnreadMessages(String username,
                                                      String friendUsername,
                                                      int limit) {
        String normalizedReceiver = normalizeUsername(username, "用户名不能为空");
        int pageSize = Math.min(Math.max(limit, 1), MAX_HISTORY_LIMIT);

        LambdaQueryWrapper<ChatMessageEntity> query = Wrappers.<ChatMessageEntity>lambdaQuery()
                .eq(ChatMessageEntity::getMessageType, "private")
                .eq(ChatMessageEntity::getReceiver, normalizedReceiver)
                .eq(ChatMessageEntity::getReadFlag, false);

        if (StringUtils.hasText(friendUsername)) {
            String normalizedFriend = normalizeUsername(friendUsername, "好友不能为空");
            ensureFriendship(normalizedReceiver, normalizedFriend);
            query.eq(ChatMessageEntity::getSender, normalizedFriend);
        }

        query.orderByAsc(ChatMessageEntity::getSentAt)
                .last("LIMIT " + pageSize);

        List<ChatMessageEntity> entities = chatMessageMapper.selectList(query);
        if (entities.isEmpty()) {
            return UnreadMessagesResponse.builder()
                    .messages(Collections.emptyList())
                    .total(0L)
                    .build();
        }

        List<ChatMessage> messages = toChatMessages(entities);

        return UnreadMessagesResponse.builder()
                .messages(messages)
                .total((long) messages.size())
                .build();
    }

    public void acknowledgeMessage(String receiver, Long messageId) {
        if (messageId == null || messageId <= 0) {
            throw new BusinessException("消息 ID 无效");
        }
        chatMessageMapper.update(null, Wrappers.<ChatMessageEntity>lambdaUpdate()
                .eq(ChatMessageEntity::getId, messageId)
                .eq(ChatMessageEntity::getMessageType, "private")
                .eq(ChatMessageEntity::getReceiver, normalizeUsername(receiver, "用户名不能为空"))
                .eq(ChatMessageEntity::getReadFlag, false)
                .set(ChatMessageEntity::getReadFlag, true));
    }

    public List<ChatMessage> fetchEntireConversation(String requester, String friend) {
        String normalizedRequester = normalizeUsername(requester, "用户名不能为空");
        String normalizedFriend = normalizeUsername(friend, "好友不能为空");
        ensureFriendship(normalizedRequester, normalizedFriend);

        List<ChatMessageEntity> entities = loadEntireConversation(normalizedRequester, normalizedFriend);
        return toChatMessages(entities);
    }

    private void ensureFriendship(String user, String friend) {
        if (!userService.areFriends(user, friend)) {
            throw new BusinessException("对方尚未与你建立好友关系");
        }
    }

    private String normalizeUsername(String username, String messageWhenBlank) {
        if (!StringUtils.hasText(username)) {
            throw new BusinessException(messageWhenBlank);
        }
        return username.trim();
    }

    private String normalizeContent(String content) {
        if (!StringUtils.hasText(content)) {
            throw new BusinessException("消息内容不能为空");
        }
        return content.trim();
    }

    private LambdaQueryWrapper<ChatMessageEntity> baseConversationQuery(String requester, String friend) {
        return Wrappers.<ChatMessageEntity>lambdaQuery()
                .eq(ChatMessageEntity::getMessageType, "private")
                .and(wrapper -> wrapper
                        .eq(ChatMessageEntity::getSender, requester)
                        .eq(ChatMessageEntity::getReceiver, friend)
                        .or()
                        .eq(ChatMessageEntity::getSender, friend)
                        .eq(ChatMessageEntity::getReceiver, requester));
    }

    private List<ChatMessageEntity> loadLatestMessages(String requester,
                                                       String friend,
                                                       ChatMessageEntity before,
                                                       int limit) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseConversationQuery(requester, friend);
        historyCursorService.applyBefore(query, before);
        query.orderByDesc(ChatMessageEntity::getSentAt).orderByDesc(ChatMessageEntity::getId)
                .last("LIMIT " + limit);
        List<ChatMessageEntity> entities = chatMessageMapper.selectList(query);
        Collections.reverse(entities);
        return entities;
    }

    private List<ChatMessageEntity> loadEntireConversation(String requester, String friend) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseConversationQuery(requester, friend);
        query.orderByAsc(ChatMessageEntity::getSentAt).orderByAsc(ChatMessageEntity::getId);
        return chatMessageMapper.selectList(query);
    }

    private List<ChatMessageEntity> loadRecentMessages(String requester,
                                                       String friend,
                                                       ChatMessageEntity before,
                                                       int limit,
                                                       long windowStart) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseConversationQuery(requester, friend);
        query.ge(ChatMessageEntity::getSentAt, windowStart);
        historyCursorService.applyBefore(query, before);
        query.orderByDesc(ChatMessageEntity::getSentAt).orderByDesc(ChatMessageEntity::getId)
                .last("LIMIT " + limit);
        List<ChatMessageEntity> entities = chatMessageMapper.selectList(query);
        Collections.reverse(entities);
        return entities;
    }

    private long countConversationMessages(String requester, String friend) {
        return chatMessageMapper.selectCount(baseConversationQuery(requester, friend));
    }

    private long countRecentMessages(String requester,
                                     String friend,
                                     ChatMessageEntity before,
                                     long windowStart) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseConversationQuery(requester, friend);
        query.ge(ChatMessageEntity::getSentAt, windowStart);
        historyCursorService.applyBefore(query, before);
        return chatMessageMapper.selectCount(query);
    }

    private boolean hasMoreAllMode(String requester,
                                   String friend,
                                   ChatMessageEntity before,
                                   List<ChatMessageEntity> entities,
                                   long totalCount) {
        if (entities.isEmpty()) {
            return false;
        }
        if (before == null) {
            return totalCount > entities.size();
        }
        ChatMessageEntity oldest = entities.get(0);
        return existsMessagesBefore(requester, friend, oldest);
    }

    private boolean hasOlderThanRecentWindow(String requester,
                                             String friend,
                                             ChatMessageEntity before,
                                             List<ChatMessageEntity> currentEntities,
                                             long windowStart,
                                             long totalCount,
                                             long recentCount) {
        if (currentEntities.isEmpty()) {
            return false;
        }
        if (before != null) {
            ChatMessageEntity oldest = currentEntities.get(0);
            return existsMessagesBefore(requester, friend, oldest);
        }
        boolean hasOlderThanWindow = totalCount > recentCount;
        if (hasOlderThanWindow) {
            return true;
        }
        ChatMessageEntity oldest = currentEntities.get(0);
        return oldest.getSentAt() > windowStart && existsMessagesBefore(requester, friend, oldest);
    }

    private boolean existsMessagesBefore(String requester, String friend, ChatMessageEntity oldest) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseConversationQuery(requester, friend);
        historyCursorService.applyBefore(query, oldest);
        return chatMessageMapper.selectCount(query) > 0;
    }

    private long resolveRecentWindowStart(ChatMessageEntity before) {
        long referencePoint = before != null ? before.getSentAt() : System.currentTimeMillis();
        long windowStart = referencePoint - RECENT_WINDOW_MILLIS;
        return Math.max(windowStart, 0);
    }

    private List<ChatMessage> toChatMessages(List<ChatMessageEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        return entities.stream()
                .map(entity -> {
                    ChatMessage message = new ChatMessage(
                        "chat",
                        entity.getSender(),
                        entity.getReceiver(),
                        entity.getContent(),
                        entity.getSentAt()
                    );
                    message.setMessageId(entity.getId());
                    return message;
                })
                .collect(Collectors.toList());
    }
}
