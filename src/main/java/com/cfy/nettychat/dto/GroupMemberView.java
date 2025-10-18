package com.cfy.nettychat.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 群成员信息视图。
 */
@Data
@Builder
public class GroupMemberView {
    private String username;
    private String role;
    private LocalDateTime joinedAt;
}

