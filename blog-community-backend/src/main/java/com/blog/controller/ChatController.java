package com.blog.controller;

import cn.hutool.core.util.IdUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.blog.dto.ChatStreamDTO;
import com.blog.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    /**
     * AI聊天流式接口。
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestBody(required = false) ChatStreamDTO req) {
        StpUtil.checkLogin();
        ChatStreamDTO body = req == null ? new ChatStreamDTO() : req;
        String sid = body.getSessionId();
        if (sid == null || sid.isBlank()) sid = "s-" + IdUtil.fastSimpleUUID();
        String conversationId = "u-" + StpUtil.getLoginIdAsLong() + ":" + sid;
        return chatService.stream(conversationId, body.getMessage());
    }
}
