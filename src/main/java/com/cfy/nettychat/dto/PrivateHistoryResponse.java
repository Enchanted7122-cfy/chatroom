package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatHistoryMode;
import com.cfy.nettychat.model.ChatMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response payload describing a slice of private chat history.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivateHistoryResponse {

    /**
     * Indicates whether the service returned a recent-only slice or the full history.
     */
    private ChatHistoryMode mode;

    /**
     * Chronologically ordered chat messages.
     */
    private List<ChatMessage> messages;

    /**
     * True when the client can request more data (older or truncated messages).
     */
    private boolean hasMore;

    /**
     * Cursor timestamp for loading the next (older) page; null when there are no older messages.
     */
    private Long nextCursor;

    /**
     * Total number of conversation messages across all time.
     */
    private long totalCount;
}

