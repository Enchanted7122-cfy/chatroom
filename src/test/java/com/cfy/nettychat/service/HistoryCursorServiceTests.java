package com.cfy.nettychat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cfy.nettychat.entity.ChatMessageEntity;
import com.cfy.nettychat.exception.BusinessException;
import com.cfy.nettychat.mapper.ChatMessageMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class HistoryCursorServiceTests {
    @Test
    void cursorIncludesSameMillisecondMessagesWithSmallerIds() {
        HistoryCursorService service = new HistoryCursorService(mock(ChatMessageMapper.class));
        var query = Wrappers.<ChatMessageEntity>lambdaQuery()
                .eq(ChatMessageEntity::getMessageType, "group")
                .eq(ChatMessageEntity::getGroupId, 3L);
        service.applyBefore(query, ChatMessageEntity.builder().id(42L).sentAt(1000L).build());
        String sql = query.getSqlSegment();
        assertTrue(sql.contains("sent_at <"), sql);
        assertTrue(sql.contains("sent_at ="), sql);
        assertTrue(sql.contains("id <"), sql);
        assertTrue(sql.contains("OR"), sql);
    }

    @Test
    void cursorMustBelongToConversation() {
        ChatMessageMapper mapper = mock(ChatMessageMapper.class);
        HistoryCursorService service = new HistoryCursorService(mapper);
        when(mapper.selectOne(any())).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.resolveCursor(42L,
                Wrappers.<ChatMessageEntity>lambdaQuery().eq(ChatMessageEntity::getGroupId, 3L)));
    }
}
