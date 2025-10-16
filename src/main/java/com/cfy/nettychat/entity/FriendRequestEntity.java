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

import java.time.LocalDateTime;

/**
 * 好友申请表，对应 chat_friend_requests。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@TableName("chat_friend_requests")
public class FriendRequestEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("from_username")
    private String fromUsername;

    @TableField("to_username")
    private String toUsername;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
