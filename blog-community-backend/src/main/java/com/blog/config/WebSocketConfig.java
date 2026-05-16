package com.blog.config;

import com.blog.websocket.PracticePaperWebSocketHandler;
import com.blog.websocket.PracticePaperWsHandshakeInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final PracticePaperWebSocketHandler practicePaperWebSocketHandler;
    private final PracticePaperWsHandshakeInterceptor handshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(practicePaperWebSocketHandler, "/ws/practice-paper")
                .addInterceptors(handshakeInterceptor)
                .setAllowedOrigins("*");
    }
}
