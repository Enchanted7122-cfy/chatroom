package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cfy.nettychat.dto.ChatHistoryResponse;
import com.cfy.nettychat.dto.UnreadMessagesResponse;
import com.cfy.nettychat.entity.ChatMessageEntity;
import com.cfy.nettychat.entity.GroupEntity;
import com.cfy.nettychat.entity.GroupMemberEntity;
import com.cfy.nettychat.entity.GroupMessageReceiptEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.ChatMessageMapper;
import com.cfy.nettychat.mapper.GroupMapper;
import com.cfy.nettychat.mapper.GroupMemberMapper;
import com.cfy.nettychat.mapper.GroupMessageReceiptMapper;
import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import com.cfy.nettychat.model.GroupMessageDispatch;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 群聊消息发送、历史查询、未读提醒等业务逻辑。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupChatService {

    private static final int MAX_HISTORY_LIMIT = 200;
    private static final long RECENT_WINDOW_MILLIS = TimeUnit.DAYS.toMillis(1);

    private final UserService userService;
    private final GroupMapper groupMapper;
    private final GroupMemberMapper groupMemberMapper;
    private final ChatMessageService chatMessageService;
    private final ChatMessageMapper chatMessageMapper;
    private final HistoryCursorService historyCursorService;
    private final GroupMessageReceiptMapper groupMessageReceiptMapper;

    /**
     * 发送群聊消息并生成未读回执。
     */
    @Transactional
    public GroupMessageDispatch sendGroupMessage(String senderUsername,
                                                 Long groupId,
                                                 String rawContent) {
        String sender = normalizeUsername(senderUsername, "发送者不能为空");
        Long resolvedGroupId = requireGroupId(groupId);
        String content = normalizeContent(rawContent);

        ensureUserExists(sender);
        GroupEntity group = requireGroup(resolvedGroupId);
        ensureGroupMember(sender, resolvedGroupId);

        long timestamp = System.currentTimeMillis();
        ChatMessageEntity entity = chatMessageService.recordMessage(
                "group",
                sender,
                null,
                resolvedGroupId,
                content,
                timestamp
        );
        ChatMessage message = new ChatMessage("group", sender, null, content, timestamp, resolvedGroupId);
        message.setMessageId(entity.getId());

        List<GroupMemberEntity> members = groupMemberMapper.selectList(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, resolvedGroupId)
        );
        if (members.isEmpty()) {
            log.warn("Group {} has no members when sending message, skipping receipts", resolvedGroupId);
            return new GroupMessageDispatch(message, Collections.singletonList(sender));
        }
        createUnreadReceipts(entity.getId(), sender, members);
        List<String> recipients = members.stream()
                .map(GroupMemberEntity::getMemberUsername)
                .collect(Collectors.toCollection(ArrayList::new));
        return new GroupMessageDispatch(message, recipients);
    }

    /**
     * 查询群聊历史记录。
     */
    public ChatHistoryResponse fetchGroupHistory(String requester,
                                                  Long groupId,
                                                  Long before,
                                                  int limit,
                                                  ChatHistoryMode requestedMode) {
        String normalizedRequester = normalizeUsername(requester, "用户名不能为空");
        ensureUserExists(normalizedRequester);
        Long resolvedGroupId = requireGroupId(groupId);
        ensureGroupMember(normalizedRequester, resolvedGroupId);
        ChatMessageEntity cursor = historyCursorService.resolveCursor(before, baseGroupQuery(resolvedGroupId));

        int pageSize = Math.min(Math.max(limit, 1), MAX_HISTORY_LIMIT);
        ChatHistoryMode mode = requestedMode != null ? requestedMode : ChatHistoryMode.RECENT;

        long totalCount = countGroupMessages(resolvedGroupId);
        if (totalCount == 0) {
            return ChatHistoryResponse.builder()
                    .groupId(resolvedGroupId)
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
            List<ChatMessageEntity> entities = loadLatestMessages(resolvedGroupId, cursor, pageSize);
            messages = toChatMessages(entities);
            hasMore = hasMoreAllMode(resolvedGroupId, cursor, entities, totalCount);
            effectiveMode = ChatHistoryMode.ALL;
        } else {
            long windowStart = resolveRecentWindowStart(cursor);
            List<ChatMessageEntity> recentEntities = loadRecentMessages(resolvedGroupId, cursor, pageSize, windowStart);
            if (recentEntities.isEmpty()) {
                List<ChatMessageEntity> fallback = loadLatestMessages(resolvedGroupId, cursor, pageSize);
                messages = toChatMessages(fallback);
                hasMore = hasMoreAllMode(resolvedGroupId, cursor, fallback, totalCount);
                effectiveMode = ChatHistoryMode.ALL;
            } else {
                messages = toChatMessages(recentEntities);
                long recentCount = countRecentMessages(resolvedGroupId, cursor, windowStart);
                boolean truncatedRecent = recentCount > recentEntities.size();
                boolean hasOlder = hasOlderThanRecentWindow(resolvedGroupId, cursor, recentEntities, windowStart, totalCount, recentCount);
                hasMore = truncatedRecent || hasOlder;
            }
        }

        Long nextCursor = messages.isEmpty() ? null : messages.get(0).getMessageId();
        return ChatHistoryResponse.builder()
                .groupId(resolvedGroupId)
                .mode(effectiveMode)
                .messages(messages)
                .hasMore(hasMore)
                .nextCursor(nextCursor)
                .totalCount(totalCount)
                .build();
    }

    /**
     * 拉取群聊未读消息；客户端确认后才标记已读。
     */
    public UnreadMessagesResponse fetchUnreadGroupMessages(String username,
                                                                Long groupId,
                                                                int limit) {
        String normalizedUsername = normalizeUsername(username, "用户名不能为空");
        ensureUserExists(normalizedUsername);
        int pageSize = Math.min(Math.max(limit, 1), MAX_HISTORY_LIMIT);

        LambdaQueryWrapper<GroupMessageReceiptEntity> query = Wrappers.<GroupMessageReceiptEntity>lambdaQuery()
                .eq(GroupMessageReceiptEntity::getMemberUsername, normalizedUsername)
                .eq(GroupMessageReceiptEntity::getReadFlag, false);
        if (groupId != null && groupId > 0) {
            Long resolvedGroupId = requireGroupId(groupId);
            ensureGroupMember(normalizedUsername, resolvedGroupId);
            query.inSql(GroupMessageReceiptEntity::getMessageId,
                    "SELECT id FROM chat_messages WHERE group_id = " + resolvedGroupId);
        }
        query.orderByAsc(GroupMessageReceiptEntity::getMessageId)
                .last("LIMIT " + pageSize);

        List<GroupMessageReceiptEntity> receipts = groupMessageReceiptMapper.selectList(query);
        if (receipts.isEmpty()) {
            return UnreadMessagesResponse.builder()
                    .messages(Collections.emptyList())
                    .total(0L)
                    .build();
        }

        List<Long> messageIds = receipts.stream()
                .map(GroupMessageReceiptEntity::getMessageId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (messageIds.isEmpty()) {
            return UnreadMessagesResponse.builder()
                    .messages(Collections.emptyList())
                    .total(0L)
                    .build();
        }

        List<ChatMessageEntity> entities = chatMessageMapper.selectBatchIds(messageIds);
        if (entities == null) {
            entities = Collections.emptyList();
        }
        entities.sort(Comparator.comparingLong(ChatMessageEntity::getSentAt));
        List<ChatMessage> messages = toChatMessages(entities);

        return UnreadMessagesResponse.builder()
                .messages(messages)
                .total(messages.size())
                .build();
    }

    public void acknowledgeMessage(String username, Long messageId) {
        if (messageId == null || messageId <= 0) {
            throw new BusinessException("消息 ID 无效");
        }
        groupMessageReceiptMapper.update(null, Wrappers.<GroupMessageReceiptEntity>lambdaUpdate()
                .eq(GroupMessageReceiptEntity::getMessageId, messageId)
                .eq(GroupMessageReceiptEntity::getMemberUsername, normalizeUsername(username, "用户名不能为空"))
                .eq(GroupMessageReceiptEntity::getReadFlag, false)
                .set(GroupMessageReceiptEntity::getReadFlag, true)
                .set(GroupMessageReceiptEntity::getReadAt, LocalDateTime.now()));
    }

    public List<String> listGroupMembers(Long groupId) {
        Long resolvedGroupId = requireGroupId(groupId);
        return groupMemberMapper.selectList(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, resolvedGroupId)
        ).stream()
                .map(GroupMemberEntity::getMemberUsername)
                .collect(Collectors.toList());
    }

    private void createUnreadReceipts(Long messageId, String sender, List<GroupMemberEntity> members) {
        if (messageId == null) {
            return;
        }
        List<GroupMessageReceiptEntity> receipts = members.stream()
                .map(member -> member.getMemberUsername())
                .filter(username -> !username.equalsIgnoreCase(sender))
                .map(username -> GroupMessageReceiptEntity.builder()
                        .messageId(messageId)
                        .memberUsername(username)
                        .readFlag(Boolean.FALSE)
                        .createdAt(LocalDateTime.now())
                        .build())
                .collect(Collectors.toList());
        if (receipts.isEmpty()) {
            return;
        }
        receipts.forEach(groupMessageReceiptMapper::insert);
    }

    private List<ChatMessage> toChatMessages(List<ChatMessageEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        return entities.stream()
                .map(entity -> {
                    ChatMessage message = new ChatMessage(
                        "group",
                        entity.getSender(),
                        null,
                        entity.getContent(),
                        entity.getSentAt(),
                        entity.getGroupId()
                    );
                    message.setMessageId(entity.getId());
                    return message;
                })
                .collect(Collectors.toList());
    }

    private List<ChatMessageEntity> loadLatestMessages(Long groupId,
                                                      ChatMessageEntity before,
                                                      int limit) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseGroupQuery(groupId);
        historyCursorService.applyBefore(query, before);
        query.orderByDesc(ChatMessageEntity::getSentAt).orderByDesc(ChatMessageEntity::getId)
                .last("LIMIT " + limit);
        List<ChatMessageEntity> entities = chatMessageMapper.selectList(query);
        Collections.reverse(entities);
        return entities;
    }

    private List<ChatMessageEntity> loadRecentMessages(Long groupId,
                                                       ChatMessageEntity before,
                                                       int limit,
                                                       long windowStart) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseGroupQuery(groupId);
        query.ge(ChatMessageEntity::getSentAt, windowStart);
        historyCursorService.applyBefore(query, before);
        query.orderByDesc(ChatMessageEntity::getSentAt).orderByDesc(ChatMessageEntity::getId)
                .last("LIMIT " + limit);
        List<ChatMessageEntity> entities = chatMessageMapper.selectList(query);
        Collections.reverse(entities);
        return entities;
    }

    private long countGroupMessages(Long groupId) {
        return chatMessageMapper.selectCount(baseGroupQuery(groupId));
    }

    private long countRecentMessages(Long groupId,
                                     ChatMessageEntity before,
                                     long windowStart) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseGroupQuery(groupId);
        query.ge(ChatMessageEntity::getSentAt, windowStart);
        historyCursorService.applyBefore(query, before);
        return chatMessageMapper.selectCount(query);
    }

    private boolean hasMoreAllMode(Long groupId,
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
        return existsMessagesBefore(groupId, oldest);
    }

    private boolean hasOlderThanRecentWindow(Long groupId,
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
            return existsMessagesBefore(groupId, oldest);
        }
        boolean hasOlderThanWindow = totalCount > recentCount;
        if (hasOlderThanWindow) {
            return true;
        }
        ChatMessageEntity oldest = currentEntities.get(0);
        return oldest.getSentAt() > windowStart && existsMessagesBefore(groupId, oldest);
    }

    private boolean existsMessagesBefore(Long groupId, ChatMessageEntity oldest) {
        LambdaQueryWrapper<ChatMessageEntity> query = baseGroupQuery(groupId);
        historyCursorService.applyBefore(query, oldest);
        return chatMessageMapper.selectCount(query) > 0;
    }

    private LambdaQueryWrapper<ChatMessageEntity> baseGroupQuery(Long groupId) {
        return Wrappers.<ChatMessageEntity>lambdaQuery()
                .eq(ChatMessageEntity::getMessageType, "group")
                .eq(ChatMessageEntity::getGroupId, groupId);
    }

    private long resolveRecentWindowStart(ChatMessageEntity before) {
        long referencePoint = before != null ? before.getSentAt() : System.currentTimeMillis();
        long windowStart = referencePoint - RECENT_WINDOW_MILLIS;
        return Math.max(windowStart, 0);
    }

    private void ensureUserExists(String username) {
        if (userService.findByUsername(username) == null) {
            throw new BusinessException("用户不存在");
        }
    }

    private void ensureGroupMember(String username, Long groupId) {
        boolean member = groupMemberMapper.selectCount(
                Wrappers.<GroupMemberEntity>lambdaQuery()
                        .eq(GroupMemberEntity::getGroupId, groupId)
                        .eq(GroupMemberEntity::getMemberUsername, username)
        ) > 0;
        if (!member) {
            throw new BusinessException("仅群成员可以参与群聊");
        }
    }

    private GroupEntity requireGroup(Long groupId) {
        GroupEntity group = groupMapper.selectById(groupId);
        if (group == null) {
            throw new BusinessException("群聊不存在");
        }
        return group;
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

    private Long requireGroupId(Long groupId) {
        if (groupId == null || groupId <= 0) {
            throw new BusinessException("群聊 ID 非法");
        }
        return groupId;
    }
}
