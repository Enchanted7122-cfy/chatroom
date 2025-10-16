package com.cfy.nettychat.model;

import lombok.Data;

/**
 * WebSocket 客户端发送的消息负载，使用简单的文本类型协议。
 */
@Data
public class ChatPayload {
    /**
     * 消息类型，例如 chat、group、system 等。
     */
    private String type;

    /**
     * 目标用户，仅用于私聊消息。
     */
    private String to;

    /**
     * 消息正文。
     */
    private String content;
}

