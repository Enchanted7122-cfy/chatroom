package com.cfy.nettychat.dto;

import lombok.Data;

/**
 * 好友请求通用请求体。
 */
@Data
public class FriendRequestCommand {
    private String targetUsername;
}

