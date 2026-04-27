package com.blog.config;

import com.blog.service.impl.ChatTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;

/**
 * Spring AI 在本项目中的核心配置：组装 {@link ChatClient}、对话记忆与日志切面。
 * <p>
 * <b>ChatClient 是什么：</b>Spring AI 提供的“对话客户端”门面，对底层大模型（本项目中为 OpenAI 兼容接口，
 * 如 DashScope）做统一封装。通过 {@code prompt().user(...).call()} 可同步要一次完整回复；
 * 通过 {@code prompt().stream().content()} 可拿到按 token/片段流式输出的 {@code Flux<String>}。
 * </p>
 * <p>
 * <b>Advisor（顾问）</b>会在每次请求前后介入：{@link MessageChatMemoryAdvisor} 负责把历史消息注入上下文并写回记忆；
 * {@link SimpleLoggerAdvisor} 负责把请求与响应打到日志里，便于排查。
 * </p>
 * <p>
 * <b>与 {@code com.blog.service.impl.ChatTools} 的关系：</b>本配置会把 ChatTools 注册进
 * {@code ChatClient.Builder.defaultTools(...)}，允许模型在需要实时数据时自动发起 tool calling。
 * </p>
 */
@Configuration
public class ChatClientConfig {

    /**
     * 构建全局使用的 {@link ChatClient} Bean（名称为 {@code blogChatClient}，与构造器注入名一致）。
     * <ul>
     *   <li>{@code defaultSystem(...)}：每条对话都会带上的系统提示，约束助手身份与回答风格。</li>
     *   <li>{@code defaultAdvisors(...)}：所有通过该 Client 发起的 prompt 都会经过这两个 Advisor。</li>
     * </ul>
     * 业务侧通过注入 {@code ChatClient blogChatClient} 即可发起对话，无需每次重复配置系统提示与 Advisor。
     *
     * @param builder            Spring Boot 自动配置的 {@link ChatClient.Builder}（已含模型、编解码等）
     * @param chatMemoryAdvisor  会话记忆顾问，需与下方 {@link #chatMemory()} 使用同一套内存实现
     * @param simpleLoggerAdvisor 简单日志顾问，打印 AI 请求/响应摘要
     * @param chatTools          工具集合（已标注 {@code @Tool}），供模型按需自动调用
     * @return 可直接用于 {@code prompt()} 链式调用的客户端实例
     */
    @Bean
    public ChatClient blogChatClient(
            ChatClient.Builder builder,
            MessageChatMemoryAdvisor chatMemoryAdvisor,
            SimpleLoggerAdvisor simpleLoggerAdvisor,
            ChatTools chatTools
    ) {
        return builder
                .defaultSystem("""
                        你是暗房博客社区的智能客服助手。
                        回答风格：简洁、准确、中文优先。
                        当问题需要实时数据时，系统会提供实时查询结果，请基于结果回答，不要编造。
                        回答尽量短句，优先给结论，再给必要说明。
                        """)
                .defaultAdvisors(simpleLoggerAdvisor, chatMemoryAdvisor)
                .defaultTools(chatTools)
                .build();
    }

    /**
     * 对话记忆实现：使用 Spring AI 自带的“滑动窗口”内存，只保留最近若干条消息，避免上下文无限膨胀。
     * <p>
     * {@link MessageChatMemoryAdvisor} 会通过 {@code advisor.param("chat_memory_conversation_id", ...)} 区分不同会话；
     * 具体窗口大小与业务里 {@link com.blog.service.impl.ChatServiceImpl} 传入的 conversationId 配合使用。
     * </p>
     *
     * @return 可供 Advisor 绑定的 {@link ChatMemory} 实例
     */
    @Bean
    public ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder().build();
    }

    /**
     * 将会话记忆挂到 {@link ChatClient} 调用链上的 Advisor。
     * <p>
     * 每次 {@code chatClient.prompt()...} 时，Advisor 会：从 {@link ChatMemory} 读取该 conversationId 的历史、
     * 拼进发给模型的消息列表；模型回复后再写回内存。业务代码里通过
     * {@code .advisors(a -> a.param(MEMORY_CONVERSATION_ID_KEY, sid))} 指定当前轮属于哪一条会话。
     * </p>
     *
     * @param chatMemory 与 {@link #chatMemory()} 同一 Bean，保证读写一致
     * @return 已绑定内存后端的 MessageChatMemoryAdvisor
     */
    @Bean
    public MessageChatMemoryAdvisor chatMemoryAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(Objects.requireNonNull(chatMemory)).build();
    }

    /**
     * 日志 Advisor：在控制台输出 Spring AI 与模型交互的摘要（具体字段由框架实现决定），便于开发期调试。
     * 生产环境若日志过多，可考虑通过日志级别或条件 Bean 关闭。
     *
     * @return SimpleLoggerAdvisor 单例
     */
    @Bean
    public SimpleLoggerAdvisor simpleLoggerAdvisor() {
        return new SimpleLoggerAdvisor();
    }
}
