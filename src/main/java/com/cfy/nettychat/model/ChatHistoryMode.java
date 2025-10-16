package com.cfy.nettychat.model;

import java.util.Locale;

/**
 * Type of chat history slice requested by the client.
 */
public enum ChatHistoryMode {

    /**
     * Return only the most recent messages (currently within 24 hours).
     */
    RECENT,

    /**
     * Return the full history, subject to pagination limits.
     */
    ALL;

    public static ChatHistoryMode fromNullableString(String value) {
        if (value == null || value.isBlank()) {
            return RECENT;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (ChatHistoryMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return RECENT;
    }
}

