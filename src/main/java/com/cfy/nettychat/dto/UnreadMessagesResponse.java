package com.cfy.nettychat.dto;

import com.cfy.nettychat.model.ChatMessage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 未读消息拉取接口的返回结果。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UnreadMessagesResponse {

    /**
     * 未读消息列表，按时间升序排列。
     */
    private List<ChatMessage> messages;

    /**
     * 返回的消息数量，便于前端快速展示徽标或角标。
     */
    private long total;
}
