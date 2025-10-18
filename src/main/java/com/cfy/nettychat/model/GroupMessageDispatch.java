package com.cfy.nettychat.model;

import lombok.Value;

import java.util.List;

/**
 * 群消息发送后的分发结果，包含消息体和群成员用户名列表。
 */
@Value
public class GroupMessageDispatch {

    ChatMessage message;

    List<String> recipients;
}
