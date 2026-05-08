package com.blog.service.impl;

import cn.hutool.core.util.StrUtil;
import com.blog.service.ChatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Objects;

/**
 * 博客 AI 助手核心实现：由 Spring AI ChatClient 处理对话与工具调用。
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

    @Override
    public Flux<String> stream(String sessionId, String userMessage) {
        String sid = StrUtil.blankToDefault(sessionId, "guest-default");
        String question = StrUtil.blankToDefault(userMessage, "").trim();
        if (StrUtil.isBlank(question)) {
            return Flux.just("请输入问题后再发送");
        }

        log.info("[chat] sid={}, q={}", sid, question);
        return chatClient.prompt()
                .user(Objects.requireNonNull(question)) // system/defaultTools 已由 ChatClientConfig 统一注入
                .advisors(advisor -> advisor
                        .param(MEMORY_CONVERSATION_ID_KEY, Objects.requireNonNull(sid))
                        .param(MEMORY_RESPONSE_SIZE_KEY, 24))
                .stream()
                .content()
                .map(chunk -> StrUtil.blankToDefault(chunk, ""))
                .doOnComplete(() -> log.info("[chat] sid={}, done", sid))
                .doOnError(ex -> log.warn("[chat] sid={}, failed: {}", sid, ex.getMessage()))
                .onErrorResume(this::chatErrorFlux);
    }

    private static boolean isToolCallException(String message) {
        return message.contains("toolInput cannot be null or empty")
                || message.contains("toolName cannot be null or empty");
    }

    private Flux<String> chatErrorFlux(Throwable ex) {
        String message = String.valueOf(ex.getMessage());
        if (isToolCallException(message)) {
            // 工具链异常时不返回模型自由发挥，避免“无依据回答”
            return Flux.just("实时数据工具调用失败，为避免错误信息，本次未生成答案，请重试");
        }
        return Flux.just("AI服务暂不可用，请稍后重试");
    }
}
