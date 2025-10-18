package com.cfy.nettychat.dto;

import lombok.Data;

/**
 * 群主处理加群申请时的指令。
 */
@Data
public class GroupJoinDecisionCommand {
    private boolean approve;
}
