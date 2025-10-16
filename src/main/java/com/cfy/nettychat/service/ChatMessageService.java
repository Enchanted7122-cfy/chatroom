package com.cfy.nettychat.service;

import com.cfy.nettychat.entity.ChatMessageEntity;
import com.cfy.nettychat.mapper.ChatMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 聊天消息业务逻辑，负责将消息写入数据库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final ChatMessageMapper chatMessageMapper;

    /**
     * 持久化聊天消息，自动填充基础字段。
     */
    @Transactional
    public void recordMessage(String messageType,
                              String sender,
                              String receiver,
                              String content,
                              long timestamp) {
        log.debug("Persisting chat message type={} sender={} receiver={}", messageType, sender, receiver);
        String normalizedReceiver = StringUtils.hasText(receiver) ? receiver : null;
        Boolean unreadFlag = normalizedReceiver != null ? Boolean.FALSE : null;
        ChatMessageEntity entity = ChatMessageEntity.builder()
                .messageType(messageType)
                .sender(sender)
                .receiver(normalizedReceiver)
                .content(content)
                .sentAt(timestamp)
                .readFlag(unreadFlag)
                .build();
        chatMessageMapper.insert(entity);
        log.trace("Chat message persisted with id={}", entity.getId());
    }
}
