package com.blog.service;

import reactor.core.publisher.Flux;

/**
 * AI 聊天业务接口。
 */
public interface ChatService {

    Flux<String> stream(String sessionId, String userMessage);
}
