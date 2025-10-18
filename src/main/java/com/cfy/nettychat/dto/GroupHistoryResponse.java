package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 群聊历史记录查询响应。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupHistoryResponse {

    private Long groupId;

    private ChatHistoryMode mode;

    private List<ChatMessage> messages;

    private boolean hasMore;

    private Long nextCursor;

    private long totalCount;
}
