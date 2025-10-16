package com.cfy.nettychat.dto;

import lombok.Data;

/**
 * HTTP 请求体：发送好友私聊消息。
 */
@Data
public class PrivateChatCommand {

    /**
     * 接收者用户名
     */
    private String targetUsername;

    /**
     * 消息内容
     */
    private String content;
}
