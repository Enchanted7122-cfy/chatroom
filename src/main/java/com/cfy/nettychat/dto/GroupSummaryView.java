package com.cfy.nettychat.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 群聊的列表摘要信息。
 */
@Data
@Builder
public class GroupSummaryView {
    private Long id;
    private String groupName;
    private String ownerUsername;
    private LocalDateTime createdAt;
    private long memberCount;
}
