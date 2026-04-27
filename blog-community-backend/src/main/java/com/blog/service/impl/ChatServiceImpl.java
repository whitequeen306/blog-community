package com.blog.service.impl;

import cn.hutool.core.util.StrUtil;
import com.blog.service.ChatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Objects;

/**
 * 博客 AI 助手的核心业务实现：由 Spring AI 的 ChatClient 统一处理对话与工具调用。
 * <p>
 * 关键变化：不再在 Java 代码里手写“意图识别 -> 分流 -> 手动调用工具”。
 * 现在改为在 {@link com.blog.config.ChatClientConfig} 里注册 {@code defaultTools(chatTools)}，
 * 由模型在一次对话流中自动决定是否调用工具，并把结果组织成最终回答。
 * </p>
 * <p>
 * <b>记忆 Advisor 参数：</b>与 {@link org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor} 约定一致，
 * {@code chat_memory_conversation_id} 区分会话，{@code chat_memory_response_size} 控制上下文窗口规模。
 * </p>
 */
@Service
@Slf4j
public class ChatServiceImpl implements ChatService {
    /**
     * 传给 MessageChatMemoryAdvisor 的会话主键参数名（与 Spring AI 文档中的 advisor param 名称一致）。
     */
    private static final String MEMORY_CONVERSATION_ID_KEY = "chat_memory_conversation_id";
    /**
     * 控制记忆窗口内保留的回复条数等相关行为（具体语义以当前 Spring AI 版本 Advisor 实现为准）。
     */
    private static final String MEMORY_RESPONSE_SIZE_KEY = "chat_memory_response_size";

    private final ChatClient chatClient;

    public ChatServiceImpl(ChatClient blogChatClient) {
        this.chatClient = blogChatClient;
    }

    /**
     * 对外暴露的 SSE 聊天流入口。
     * <p>
     * 直接走 Spring AI 的流式调用链，由模型按需自动调用已注册的 tools。
     * </p>
     *
     * @param sessionId   已由 Controller 拼好的会话 ID（含用户前缀），会原样传给 Advisor 作记忆键
     * @param userMessage 用户输入；空串会立即返回一条 {@code error} 事件
     * @return SSE 流：正常时为多个 {@code chunk} + 末尾 {@code done}；异常时经 {@link #chatErrorFlux} 转为 {@code error}
     */
    @Override
    public Flux<ServerSentEvent<String>> stream(String sessionId, String userMessage) {
        String sid = StrUtil.blankToDefault(sessionId, "guest-default");
        String question = StrUtil.blankToDefault(userMessage, "").trim();
        if (StrUtil.isBlank(question)) {
            return Flux.just(event("error", "请输入问题后再发送"));
        }

        log.info("[chat] sid={}, q={}", sid, question);
        return chatClient.prompt()
                .system("""
                        你是暗房博客社区智能助手。
                        回答规则：
                        1) 使用中文，回答简洁，优先给结论；
                        2) 涉及“最新文章、热门作者、最热文章、阅读量最高、按分类推荐、产品介绍”等实时信息时，
                           必须优先调用已提供的工具获取数据，不要凭空编造；
                        3) 工具结果为空时明确说明“暂无相关数据”；
                        4) 若用户要求数量，尽量按用户数量回答；未明确数量时给出 1~3 条核心结果。
                        """)
                .user(Objects.requireNonNull(question))
                .advisors(advisor -> advisor
                        .param(MEMORY_CONVERSATION_ID_KEY, Objects.requireNonNull(sid))
                        .param(MEMORY_RESPONSE_SIZE_KEY, 24))
                .stream()
                .content()
                .map(chunk -> event("chunk", chunk))
                .concatWith(Flux.just(event("done", "[DONE]")))
                .doOnComplete(() -> log.info("[chat] sid={}, done", sid))
                .doOnError(ex -> log.warn("[chat] sid={}, failed: {}", sid, ex.getMessage()))
                .onErrorResume(ChatServiceImpl::chatErrorFlux);
    }

    /**
     * 将底层异常（含 Spring AI 与模型交互失败）转换为用户可见的一条 SSE {@code error} 事件，
     * 避免异常直接打断连接却不给前端提示。对部分已知文案做特殊友好提示。
     *
     * @param ex Reactor 或 ChatClient 链路上抛出的异常
     * @return 仅含一条或一条错误事件的 Flux
     */
    private static Flux<ServerSentEvent<String>> chatErrorFlux(Throwable ex) {
        String message = String.valueOf(ex.getMessage());
        if (message.contains("toolInput cannot be null or empty")
                || message.contains("toolName cannot be null or empty")) {
            return Flux.just(event("error", "AI工具调用异常，请重试或换一种问法"));
        }
        return Flux.just(event("error", "AI服务暂不可用，请稍后重试"));
    }

    /**
     * 构造一条 SSE 事件：设置事件名（前端可用 {@code event:} 区分）与字符串正文。
     *
     * @param name SSE 事件类型，如 chunk / done / error
     * @param data 负载字符串，允许为空串
     * @return Spring 封装的 {@link ServerSentEvent}
     */
    private static ServerSentEvent<String> event(String name, String data) {
        return ServerSentEvent.<String>builder()
                .event(Objects.requireNonNull(name))
                .data(data == null ? "" : data)
                .build();
    }
}
