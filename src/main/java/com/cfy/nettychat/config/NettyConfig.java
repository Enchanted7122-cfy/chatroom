package com.cfy.nettychat.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.stereotype.Component;

/**
 * Netty runtime configuration bound from {@code application.yaml}.
 */
@Data
@Component
@ConfigurationProperties(prefix = "netty")
public class NettyConfig {

    /**
     * TCP port exposed by the Netty WebSocket server.
     */
    private int port;

    @NestedConfigurationProperty
    private Websocket websocket = new Websocket();

    public String getWebsocketPath() {
        return websocket != null ? websocket.getPath() : "/ws";
    }

    /**
     * Setter retained so Spring can swap the nested object during binding.
     */
    public void setWebsocket(Websocket websocket) {
        this.websocket = (websocket != null) ? websocket : new Websocket();
    }

    @Data
    public static class Websocket {
        /**
         * WebSocket handshake path exposed by Netty.
         */
        private String path = "/ws";
    }
}
