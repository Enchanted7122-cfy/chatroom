package com.cfy.nettychat.dto;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

/**
 * 对外展示可加群信息，为加群搜索场景提供辅助状态。
 */
@Value
@Builder
public class GroupJoinCandidateView {
    Long id;
    String groupName;
    String ownerUsername;
    LocalDateTime createdAt;
    boolean member;
    boolean pending;
}
