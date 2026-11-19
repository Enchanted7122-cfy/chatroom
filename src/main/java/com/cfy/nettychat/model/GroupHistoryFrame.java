package com.cfy.nettychat.model;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * WebSocket payload for group chat history slices.
 */
@Getter
@Builder
public class GroupHistoryFrame {

    @Builder.Default
    private final String type = "group_history";

    private final Long groupId;

    private final ChatHistoryMode mode;

    private final List<ChatMessage> messages;

    private final boolean hasMore;

    /** Oldest message ID, passed back as before for the next page. */
    private final Long nextCursor;

    private final long totalCount;
}
