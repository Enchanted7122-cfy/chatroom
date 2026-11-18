package com.cfy.nettychat.model;

import lombok.Data;

/**
 * WebSocket 服务端下发给客户端的标准消息体。
 */
@Data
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

    /**
     * 群聊消息所属的群 ID，私聊消息为空。
     */
    private Long groupId;

    /** 持久化消息 ID，客户端用它确认和去重。 */
    private Long messageId;

    public ChatMessage(String type, String from, String to, String content, long timestamp) {
        this(type, from, to, content, timestamp, null);
    }

    public ChatMessage(String type, String from, String to, String content, long timestamp, Long groupId) {
        this.type = type;
        this.from = from;
        this.to = to;
        this.content = content;
        this.timestamp = timestamp;
        this.groupId = groupId;
    }
}

