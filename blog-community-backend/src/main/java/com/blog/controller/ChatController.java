package com.blog.controller;

import cn.hutool.core.util.IdUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.blog.dto.ChatStreamDTO;
import com.blog.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * AI 聊天 HTTP 入口（JSON 文本流式响应）。
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    @PostMapping(value = "/stream", produces = MediaType.APPLICATION_JSON_VALUE)
    public Flux<String> stream(@RequestBody(required = false) ChatStreamDTO req) {
        StpUtil.checkLogin();
        ChatStreamDTO body = req == null ? new ChatStreamDTO() : req;
        String sid = body.getSessionId();
        if (sid == null || sid.isBlank()) sid = "s-" + IdUtil.fastSimpleUUID();
        String conversationId = "u-" + StpUtil.getLoginIdAsLong() + ":" + sid;
        return chatService.stream(conversationId, body.getMessage());
    }
}
