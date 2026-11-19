package com.cfy.nettychat.model;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * WebSocket payload that delivers a slice of private chat history.
 */
@Getter
@Builder
public class ChatHistoryFrame {

    /**
     * Distinguishes history frames from regular chat messages on the client side.
     */
    @Builder.Default
    private final String type = "history";

    /**
     * Target friend whose conversation history is returned.
     */
    private final String friend;

    /**
     * Effective history mode applied by the backend.
     */
    private final ChatHistoryMode mode;

    /**
     * Chronologically ordered chat messages.
     */
    private final List<ChatMessage> messages;

    /**
     * Indicates if the client can request more (older) messages.
     */
    private final boolean hasMore;

    /**
     * Oldest message ID to pass as before when requesting the next page.
     */
    private final Long nextCursor;

    /**
     * Total conversation message count.
     */
    private final long totalCount;
}

