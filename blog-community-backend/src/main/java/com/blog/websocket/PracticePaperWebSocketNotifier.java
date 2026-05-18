package com.blog.websocket;

import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

@Component
@Slf4j
public class PracticePaperWebSocketNotifier {

    private final Map<Long, Set<WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();

    public void register(Long userId, WebSocketSession session) {
        sessionsByUser.computeIfAbsent(userId, k -> new CopyOnWriteArraySet<>()).add(session);
        log.info("WebSocket 已连接, userId={}, sessionId={}, remote={}",
                userId, session.getId(), session.getRemoteAddress());
    }

    public void unregister(Long userId, WebSocketSession session, CloseStatus status) {
        Set<WebSocketSession> set = sessionsByUser.get(userId);
        if (set != null) {
            set.remove(session);
            if (set.isEmpty()) {
                sessionsByUser.remove(userId);
            }
        }
        String reason = status == null ? "unknown" : status.toString();
        log.info("WebSocket 连接断开, userId={}, sessionId={}, closeCode={}, closeReason={}",
                userId, session.getId(), status == null ? null : status.getCode(), reason);
    }

    public void notifyPaperReady(Long userId,
                                 Long paperId,
                                 String status,
                                 Boolean includeAnswers,
                                 String errorMessage,
                                 String topic) {
        PracticePaperWsPayload payload = PracticePaperWsPayload.ready(
                paperId, status, includeAnswers, errorMessage, topic);
        String json = JSONUtil.toJsonStr(payload);
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            log.info("WebSocket 推送跳过（用户无在线连接）, userId={}, paperId={}, status={}", userId, paperId, status);
            return;
        }
        TextMessage message = new TextMessage(json);
        LocalDateTime pushTime = LocalDateTime.now();
        for (WebSocketSession session : sessions) {
            if (session == null || !session.isOpen()) {
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(message);
                }
                log.info("WebSocket 推送成功, userId={}, paperId={}, status={}, pushTime={}, sessionId={}",
                        userId, paperId, status, pushTime, session.getId());
            } catch (IOException e) {
                log.error("WebSocket 推送失败, userId={}, paperId={}, status={}, sessionId={}, reason={}",
                        userId, paperId, status, session.getId(), e.getMessage(), e);
            }
        }
    }
}
