package com.cfy.nettychat.netty;

import com.cfy.nettychat.config.NettyConfig;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.stream.ChunkedWriteHandler;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeUnit;

/**
 * 配置 WebSocket 通道所需的基础处理器链路。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final NettyConfig nettyConfig;
    private final ChatHandler chatHandler;
    private final ChatBusinessExecutor chatBusinessExecutor;

    @Override
    protected void initChannel(SocketChannel ch) {
        String websocketPath = nettyConfig.getWebsocketPath();
        if (!StringUtils.hasText(websocketPath)) {
            log.error("Resolved WebSocket path is blank, falling back to /ws");
            websocketPath = "/ws";
        }
        WebSocketServerProtocolConfig wsConfig = WebSocketServerProtocolConfig.newBuilder()
                .websocketPath(websocketPath)
                // handshake URLs may carry query parameters (token), so allow prefix matches
                .checkStartsWith(true)
                .build();

        log.info("Initializing pipeline for channel {} (remote={}) with websocketPath={}",
                ch.id(), ch.remoteAddress(), wsConfig.websocketPath());

        ch.pipeline()
                // Netty built-in logging to trace inbound/outbound events
                .addLast(new LoggingHandler(LogLevel.DEBUG))
                .addLast(new HttpServerCodec())
                // 支持大数据流
                .addLast(new ChunkedWriteHandler())
                // 聚合 HTTP 消息
                .addLast(new HttpObjectAggregator(64 * 1024))
                // 心跳检测，读/写空闲自动触发 IdleStateEvent
                .addLast(new IdleStateHandler(10, 10, 20, TimeUnit.SECONDS))
                // WebSocket 协议处理器，内置握手和控制帧处理
                .addLast(new WebSocketServerProtocolHandler(wsConfig))
                // 自定义业务处理器
                .addLast(chatBusinessExecutor.group(), chatHandler);
    }
}
