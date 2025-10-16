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
 * 好友关系表，对应 chat_friendships。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@TableName("chat_friendships")
public class FriendshipEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_username")
    private String ownerUsername;

    @TableField("friend_username")
    private String friendUsername;
}
