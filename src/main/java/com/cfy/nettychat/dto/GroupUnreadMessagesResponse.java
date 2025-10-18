package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 群聊未读消息拉取响应。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GroupUnreadMessagesResponse {

    private List<ChatMessage> messages;

    private long total;
}
