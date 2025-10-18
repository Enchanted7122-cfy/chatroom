package com.cfy.nettychat.dto;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

/**
 * 群聊加群申请视图。
 */
@Value
@Builder
public class GroupJoinRequestView {
    Long id;
    Long groupId;
    String groupName;
    String ownerUsername;
    String requesterUsername;
    String status;
    LocalDateTime createdAt;
    LocalDateTime respondedAt;
    String respondedBy;
}
