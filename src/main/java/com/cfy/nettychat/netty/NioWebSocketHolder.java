package com.cfy.nettychat.netty;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.util.concurrent.GlobalEventExecutor;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 用于存储和管理所有客户端 Channel。
 */
public class NioWebSocketHolder {

    /**
     * 用户名与 Channel 的映射。
     */
    public static final ConcurrentHashMap<String, Channel> USER_CHANNEL_MAP = new ConcurrentHashMap<>();

    /**
     * ChannelId 与用户名的映射，便于在 Channel 事件中反查用户。
     */
    public static final ConcurrentHashMap<ChannelId, String> CHANNEL_USER_MAP = new ConcurrentHashMap<>();

    /**
     * 活跃 Channel 集合。
     */
    public static final ChannelGroup CHANNEL_GROUP = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);

    private NioWebSocketHolder() {
    }

    /**
     * 将用户和 Channel 关联，若存在旧连接则替换。
     */
    public static void bind(String username, Channel channel) {
        Channel previous = USER_CHANNEL_MAP.put(username, channel);
        if (previous != null && previous != channel) {
            CHANNEL_GROUP.remove(previous);
        }
        CHANNEL_USER_MAP.put(channel.id(), username);
        CHANNEL_GROUP.add(channel);
    }

    /**
     * 获取指定用户的 Channel。
     */
    public static Channel getChannel(String username) {
        return USER_CHANNEL_MAP.get(username);
    }

    /**
     * 解绑 Channel，并从集合中移除。
     */
    public static void remove(Channel channel) {
        String username = CHANNEL_USER_MAP.remove(channel.id());
        if (username != null) {
            USER_CHANNEL_MAP.remove(username, channel);
        }
        CHANNEL_GROUP.remove(channel);
    }

    /**
     * 根据用户名移除 Channel。
     */
    public static void removeByUsername(String username) {
        Channel channel = USER_CHANNEL_MAP.remove(username);
        if (channel != null) {
            CHANNEL_USER_MAP.remove(channel.id());
            CHANNEL_GROUP.remove(channel);
        }
    }

    /**
     * 根据 Channel 获取绑定的用户名。
     */
    public static String getUsername(Channel channel) {
        return CHANNEL_USER_MAP.get(channel.id());
    }
}

