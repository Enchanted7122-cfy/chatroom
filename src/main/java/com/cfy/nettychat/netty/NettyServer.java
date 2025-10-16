package com.cfy.nettychat.netty;

import com.cfy.nettychat.config.NettyConfig;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 封装 Netty 服务器的启动与关闭逻辑。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NettyServer {

    private final NettyConfig nettyConfig;
    private final WebSocketChannelInitializer webSocketChannelInitializer;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;

    /**
     * Spring 容器初始化完成后启动 Netty 服务。
     */
    @PostConstruct
    public void start() {
        new Thread(this::initServer, "netty-websocket-server").start();
    }

    private void initServer() {
        bossGroup = new NioEventLoopGroup(1);
        workerGroup = new NioEventLoopGroup();
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(webSocketChannelInitializer);

            log.info("Netty WebSocket 服务启动，监听端口 {}", nettyConfig.getPort());
            ChannelFuture future = bootstrap.bind(nettyConfig.getPort()).sync();
            future.channel().closeFuture().sync();
        } catch (InterruptedException e) {
            log.error("Netty 服务运行中断", e);
            Thread.currentThread().interrupt();
        } finally {
            destroy();
        }
    }

    /**
     * Spring 容器销毁前，优雅关闭线程池。
     */
    @PreDestroy
    public void destroy() {
        log.info("正在关闭 Netty 服务...");
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        log.info("Netty 服务已停止");
    }
}

