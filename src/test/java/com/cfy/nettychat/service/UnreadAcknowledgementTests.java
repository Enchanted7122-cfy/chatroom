package com.cfy.nettychat.service;

import com.cfy.nettychat.entity.ChatMessageEntity;
import com.cfy.nettychat.entity.GroupMessageReceiptEntity;
import com.cfy.nettychat.entity.UserEntity;
import com.cfy.nettychat.mapper.ChatMessageMapper;
import com.cfy.nettychat.mapper.GroupMapper;
import com.cfy.nettychat.mapper.GroupMemberMapper;
import com.cfy.nettychat.mapper.GroupMessageReceiptMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UnreadAcknowledgementTests {

    @Test
    void fetchingPrivateMessagesDoesNotMarkThemRead() {
        UserService users = mock(UserService.class);
        ChatMessageMapper messages = mock(ChatMessageMapper.class);
        UserChatService service = new UserChatService(users, mock(ChatMessageService.class), messages, mock(HistoryCursorService.class));
        when(messages.selectList(any())).thenReturn(List.of(ChatMessageEntity.builder()
                .id(42L).messageType("private").sender("alice").receiver("bob")
                .content("hello").sentAt(1L).readFlag(false).build()));

        assertEquals(42L, service.fetchUnreadMessages("bob", null, 20).getMessages().get(0).getMessageId());
        verify(messages, never()).update(any(), any());
        service.acknowledgeMessage("bob", 42L);
        verify(messages).update(any(), any());
    }

    @Test
    void fetchingGroupMessagesDoesNotMarkThemRead() {
        UserService users = mock(UserService.class);
        ChatMessageMapper messages = mock(ChatMessageMapper.class);
        GroupMessageReceiptMapper receipts = mock(GroupMessageReceiptMapper.class);
        GroupChatService service = new GroupChatService(users, mock(GroupMapper.class),
                mock(GroupMemberMapper.class), mock(ChatMessageService.class), messages, mock(HistoryCursorService.class), receipts);
        when(users.findByUsername("bob")).thenReturn(UserEntity.builder().username("bob").build());
        when(receipts.selectList(any())).thenReturn(List.of(GroupMessageReceiptEntity.builder()
                .id(7L).messageId(42L).memberUsername("bob").readFlag(false).build()));
        when(messages.selectBatchIds(any())).thenReturn(new ArrayList<>(List.of(ChatMessageEntity.builder()
                .id(42L).messageType("group").sender("alice").groupId(3L)
                .content("hello").sentAt(1L).build())));

        assertEquals(42L, service.fetchUnreadGroupMessages("bob", null, 20).getMessages().get(0).getMessageId());
        verify(receipts, never()).update(any(), any());
        service.acknowledgeMessage("bob", 42L);
        verify(receipts).update(any(), any());
    }
}
