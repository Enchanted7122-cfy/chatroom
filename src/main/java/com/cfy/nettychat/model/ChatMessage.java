package com.cfy.nettychat.model;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * WebSocket 服务端下发给客户端的标准消息体。
 */
@Data
@AllArgsConstructor
public class ChatMessage {

    /**
     * 消息类型：system/chat/group。
     */
    private String type;

    /**
     * 消息发送者用户名。
     */
    private String from;

    /**
     * 消息接收者用户名，系统广播时为空。
     */
    private String to;

    /**
     * 消息正文。
     */
    private String content;

    /**
     * 时间戳（毫秒）。
     */
    private long timestamp;
}

