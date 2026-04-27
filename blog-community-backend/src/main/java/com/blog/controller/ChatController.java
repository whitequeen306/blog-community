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

/**
 * AI 聊天 HTTP 入口。将 Spring WebMvc 与 Spring AI + Reactor 结合：返回类型为 {@link Flux}，
 * Spring 会使用 {@link org.springframework.http.codec.ServerSentEventHttpMessageWriter}
 * 把流式事件以 {@code text/event-stream} 写给客户端（与 WebFlux 控制器用法类似，但本项目主栈仍是 MVC）。
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    /**
     * AI 聊天流式接口（SSE）。
     * <p>
     * <b>鉴权：</b>显式调用 {@link StpUtil#checkLogin()}，与 Sa-Token 白名单配合后，实际仍要求已登录用户。
     * </p>
     * <p>
     * <b>会话 ID：</b>若请求体未带 {@link ChatStreamDTO#getSessionId()}，则服务端生成 {@code s-} 前缀的 UUID，
     * 再与登录用户 ID 拼成 {@code u-{userId}:{sid}} 传入 {@link ChatService#stream}，保证记忆按用户+前端会话隔离。
     * </p>
     * <p>
     * <b>Spring AI 调用链：</b>不在 Controller 内直接写 {@code ChatClient}，而是委托 {@link ChatService}，
     * 便于单元测试与复用意图路由、工具取数等逻辑。
     * </p>
     *
     * @param req 可选请求体；字段均可为空，空消息由 Service 层返回友好错误事件
     * @return MIME 为 {@value MediaType#TEXT_EVENT_STREAM_VALUE} 的 SSE 流，每条为 {@link ServerSentEvent}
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
