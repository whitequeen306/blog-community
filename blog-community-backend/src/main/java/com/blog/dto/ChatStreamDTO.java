package com.blog.dto;

import lombok.Data;

@Data
public class ChatStreamDTO {
    /**
     * 会话ID（前端本地持久化后带上）。
     */
    private String sessionId;

    /**
     * 当前用户输入内容。
     */
    private String message;
}
