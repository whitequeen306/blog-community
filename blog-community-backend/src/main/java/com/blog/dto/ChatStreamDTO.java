package com.blog.dto;

import lombok.Data;

/**
 * 前端调用 {@code POST /api/chat/stream} 时的 JSON 体。
 * <p>
 * 与 Spring AI 无直接类型耦合，仅作为 HTTP 契约；会话维度由 {@link #sessionId} 与后端拼接的用户前缀共同决定。
 * </p>
 */
@Data
public class ChatStreamDTO {
    /**
     * 前端本地生成的会话标识，用于多轮对话记忆对齐；同一用户下不同 tab 可使用不同 sessionId。
     * 若为空，由 {@link com.blog.controller.ChatController} 自动生成并仍可完成当次对话，但刷新后无法延续同一会话记忆。
     */
    private String sessionId;

    /**
     * 用户本轮输入的自然语言问题；会进入 Spring AI {@code ChatClient} 的 user 消息。
     */
    private String message;
}
