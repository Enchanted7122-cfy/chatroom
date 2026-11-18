package com.cfy.nettychat.model;

import lombok.Data;

/**
 * WebSocket 客户端发送的消息负载，使用简单的文本类型协议。
 */
@Data
public class ChatPayload {

    /**
     * 消息类型，例如 chat、group、history、system。
     */
    private String type;

    /**
     * 目标用户，仅用于私聊消息及历史查询。
     */
    private String to;

    /**
     * 群聊消息或历史查询目标群 ID。
     */
    private Long groupId;

    /**
     * 消息正文（私聊发送时使用）。
     */
    private String content;

    /**
     * 历史消息查询时使用的时间游标（只返回早于该时间戳的记录）。
     */
    private Long before;

    /**
     * 历史消息查询时所需的条数上限。
     */
    private Integer limit;

    /**
     * 历史消息查询模式，默认返回全部（all）。
     */
    private String mode;

    /** ack 消息对应的持久化消息 ID。 */
    private Long messageId;

    /** ack 对应 chat 或 group。 */
    private String messageType;
}
