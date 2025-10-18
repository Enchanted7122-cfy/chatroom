package com.cfy.nettychat.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 推送给前端的群聊邀请通知。
 */
@Data
@Builder
public class GroupInvitationNotification {
    /**
     * 固定的通知类型，用于前端区分处理逻辑。
     */
    @Builder.Default
    private String type = "group_invitation";

    /**
     * 通知动作，示例：created、accepted、rejected。
     */
    private String action;

    /**
     * 邀请详情。
     */
    private GroupInvitationView invitation;

    /**
     * 邀请被接受后返回的群聊摘要，可为空。
     */
    private GroupSummaryView group;
}
