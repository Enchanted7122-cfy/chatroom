package com.cfy.nettychat.netty;

import com.cfy.nettychat.config.NettyConfig;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.util.concurrent.EventExecutorGroup;
import io.netty.util.concurrent.RejectedExecutionHandlers;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

/** 将 ChatHandler 的阻塞业务事件从 I/O event loop 移到有界线程池。 */
@Component
public class ChatBusinessExecutor {

    private final EventExecutorGroup group;

    public ChatBusinessExecutor(NettyConfig config) {
        if (config.getBusinessThreads() <= 0 || config.getBusinessQueueSize() < 16) {
            throw new IllegalArgumentException("Netty businessThreads 必须大于 0，businessQueueSize 至少为 16");
        }
        group = new DefaultEventExecutorGroup(
                config.getBusinessThreads(),
                runnable -> {
                    Thread thread = new Thread(runnable, "netty-chat-business");
                    thread.setDaemon(true);
                    return thread;
                },
                config.getBusinessQueueSize(),
                RejectedExecutionHandlers.reject());
    }

    public EventExecutorGroup group() {
        return group;
    }

    @PreDestroy
    public void shutdown() {
        group.shutdownGracefully();
    }
}
