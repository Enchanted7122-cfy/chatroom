package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 私聊和群聊共用的未读消息响应。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UnreadMessagesResponse {
    private List<ChatMessage> messages;
    private long total;
}
