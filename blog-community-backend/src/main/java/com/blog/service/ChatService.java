package com.blog.service;

import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

public interface ChatService {
    /**
     * 聊天流式输出。
     */
    Flux<ServerSentEvent<String>> stream(String sessionId, String userMessage);
}
