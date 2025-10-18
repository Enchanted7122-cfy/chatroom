package com.cfy.nettychat.dto;

import lombok.Data;

/**
 * 发送建群邀请的请求体。
 */
@Data
public class GroupInviteCommand {
    private String targetUsername;
    private String groupName;
}
