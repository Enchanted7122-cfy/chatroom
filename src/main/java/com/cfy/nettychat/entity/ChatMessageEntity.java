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

/**
 * 聊天消息表，对应 chat_messages。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("chat_messages")
public class ChatMessageEntity {

    /**
     * 主键自增 ID。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 消息类型，例如 private、group、system。
     */
    private String messageType;

    /**
     * 发送者用户名。
     */
    private String sender;

    /**
     * 接收者用户名，群聊消息可以为 null。
     */
    private String receiver;

    /**
     * 群聊消息所属的群 ID，私聊消息为空。
     */
    @TableField("group_id")
    private Long groupId;

    /**
     * 消息内容。
     */
    private String content;

    /**
     * 消息发送时间戳（毫秒）。
     */
    private Long sentAt;

    /**
     * 是否已读标记（仅私聊消息使用），0 表示未读，1 表示已读。
     */
    @TableField("is_read")
    private Boolean readFlag;
}
