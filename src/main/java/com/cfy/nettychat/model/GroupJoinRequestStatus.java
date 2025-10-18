package com.cfy.nettychat.model;

import org.springframework.util.StringUtils;

/**
 * 群聊加群申请状态。
 */
public enum GroupJoinRequestStatus {
    PENDING,
    APPROVED,
    REJECTED;

    public static GroupJoinRequestStatus fromNullableString(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return GroupJoinRequestStatus.valueOf(value.trim().toUpperCase());
    }
}
