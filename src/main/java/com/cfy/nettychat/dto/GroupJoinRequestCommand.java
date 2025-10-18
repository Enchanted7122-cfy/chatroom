package com.cfy.nettychat.dto;

import lombok.Data;

/**
 * 客户端提交加群申请的请求体。
 */
@Data
public class GroupJoinRequestCommand {
    private Long groupId;
}
