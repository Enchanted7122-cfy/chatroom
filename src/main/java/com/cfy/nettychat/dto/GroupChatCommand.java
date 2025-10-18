package com.cfy.nettychat.dto;

import lombok.Data;

/**
 * REST 请求体：发送群聊消息。
 */
@Data
public class GroupChatCommand {

    /**
     * 目标群聊 ID。
     */
    private Long groupId;

    /**
     * 消息内容。
     */
    private String content;
}
