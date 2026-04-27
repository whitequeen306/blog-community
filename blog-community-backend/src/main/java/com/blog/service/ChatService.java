package com.blog.service;

import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

/**
 * AI 聊天业务接口。实现类内部使用 Spring AI {@link org.springframework.ai.chat.client.ChatClient}
 * 与 Reactor {@link Flux} 将模型输出封装为 SSE（Server-Sent Events）事件流，供前端逐段展示。
 */
public interface ChatService {

    /**
     * 根据会话标识与用户输入，返回一条可订阅的 SSE 流。
     * <p>
     * 流中事件类型由实现类约定（例如 {@code chunk} 表示正文片段、{@code done} 表示结束、{@code error} 表示错误），
     * 前端应按 {@code event} 字段解析，而不是只读 {@code data}。
     * </p>
     *
     * @param sessionId   会话唯一标识，用于对话记忆隔离；建议包含用户维度，避免多用户串会话
     * @param userMessage 用户当前轮输入的纯文本
     * @return 无限流或有限流，元素为 {@link ServerSentEvent}，{@code data()} 为字符串负载
     */
    Flux<ServerSentEvent<String>> stream(String sessionId, String userMessage);
}
