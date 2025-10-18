package com.cfy.nettychat.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 建群邀请记录，对应 chat_group_invitations 表。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("chat_group_invitations")
public class GroupInvitationEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("inviter_username")
    private String inviterUsername;

    @TableField("invitee_username")
    private String inviteeUsername;

    @TableField("group_name")
    private String groupName;

    @TableField("invitation_status")
    private String status;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("responded_at")
    private LocalDateTime respondedAt;

    @TableField("result_group_id")
    private Long resultGroupId;
}
