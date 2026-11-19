package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cfy.nettychat.entity.ChatMessageEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.ChatMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Shared stable history cursor rules for private and group conversations. */
@Component
@RequiredArgsConstructor
public class HistoryCursorService {
    private final ChatMessageMapper chatMessageMapper;

    public ChatMessageEntity resolveCursor(Long before, LambdaQueryWrapper<ChatMessageEntity> scope) {
        if (before == null) return null;
        if (before <= 0) throw new BusinessException("历史游标无效");
        scope.eq(ChatMessageEntity::getId, before);
        ChatMessageEntity cursor = chatMessageMapper.selectOne(scope);
        if (cursor == null) throw new BusinessException("历史游标无效");
        return cursor;
    }

    public void applyBefore(LambdaQueryWrapper<ChatMessageEntity> query, ChatMessageEntity cursor) {
        if (cursor != null) {
            query.and(q -> q.lt(ChatMessageEntity::getSentAt, cursor.getSentAt())
                    .or(o -> o.eq(ChatMessageEntity::getSentAt, cursor.getSentAt())
                            .lt(ChatMessageEntity::getId, cursor.getId())));
        }
    }

}
