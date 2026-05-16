package com.blog.websocket;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
@RequiredArgsConstructor
@Slf4j
public class PracticePaperWebSocketHandler extends TextWebSocketHandler {

    private final PracticePaperWebSocketNotifier notifier;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = (Long) session.getAttributes().get(PracticePaperWsHandshakeInterceptor.ATTR_USER_ID);
        if (userId == null) {
            try {
                session.close(CloseStatus.NOT_ACCEPTABLE);
            } catch (Exception ignored) {
                // ignore
            }
            return;
        }
        notifier.register(userId, session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = (Long) session.getAttributes().get(PracticePaperWsHandshakeInterceptor.ATTR_USER_ID);
        if (userId != null) {
            notifier.unregister(userId, session, status);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        log.debug("WebSocket 收到客户端消息（忽略）, sessionId={}, payload={}", session.getId(), message.getPayload());
    }
}
