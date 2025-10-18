package com.cfy.nettychat.model;

import org.springframework.util.StringUtils;

/**
 * 建群邀请记录在数据库中的状态枚举。
 */
public enum GroupInvitationStatus {
    PENDING,
    ACCEPTED,
    REJECTED;

    public static GroupInvitationStatus fromString(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return GroupInvitationStatus.valueOf(value.toUpperCase());
    }
}
