package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatHistoryMode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChatResponseSerializationTests {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void privateHistoryOmitsGroupIdWhileGroupHistoryIncludesIt() throws Exception {
        ChatHistoryResponse response = ChatHistoryResponse.builder()
                .mode(ChatHistoryMode.ALL)
                .messages(List.of())
                .totalCount(0)
                .build();

        assertThat(mapper.readTree(mapper.writeValueAsString(response))).isEqualTo(mapper.readTree("""
                {"mode":"ALL","messages":[],"hasMore":false,"nextCursor":null,"totalCount":0}
                """));

        response.setGroupId(42L);
        assertThat(mapper.readTree(mapper.writeValueAsString(response))).isEqualTo(mapper.readTree("""
                {"groupId":42,"mode":"ALL","messages":[],"hasMore":false,"nextCursor":null,"totalCount":0}
                """));
    }

    @Test
    void unreadResponseKeepsTheSharedWireShape() throws Exception {
        String json = mapper.writeValueAsString(UnreadMessagesResponse.builder()
                .messages(List.of())
                .total(0)
                .build());

        assertThat(mapper.readTree(json)).isEqualTo(mapper.readTree("{\"messages\":[],\"total\":0}"));
    }
}
