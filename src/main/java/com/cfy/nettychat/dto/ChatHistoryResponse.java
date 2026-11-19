package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 私聊和群聊共用的历史消息响应；私聊时不输出 groupId。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatHistoryResponse {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long groupId;
    private ChatHistoryMode mode;
    private List<ChatMessage> messages;
    private boolean hasMore;
    /** Oldest message ID, passed back as before for the next page. */
    private Long nextCursor;
    private long totalCount;
}
