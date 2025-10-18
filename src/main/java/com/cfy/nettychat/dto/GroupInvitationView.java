package com.cfy.nettychat.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 返回给客户端的建群邀请详情。
 */
@Data
@Builder
public class GroupInvitationView {
    private Long id;
    private String inviterUsername;
    private String inviteeUsername;
    private String groupName;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime respondedAt;
    private Long resultGroupId;
}
