package com.blog.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;

@Configuration
public class ChatClientConfig {
    /**
     * 统一注册聊天客户端，内置系统提示词与工具。
     */
    @Bean
    public ChatClient blogChatClient(
            ChatClient.Builder builder,
            MessageChatMemoryAdvisor chatMemoryAdvisor,
            SimpleLoggerAdvisor simpleLoggerAdvisor
    ) {
        return builder
                .defaultSystem("""
                        你是暗房博客社区的智能客服助手。
                        回答风格：简洁、准确、中文优先。
                        当问题需要实时数据时，系统会提供实时查询结果，请基于结果回答，不要编造。
                        回答尽量短句，优先给结论，再给必要说明。
                        """)
                .defaultAdvisors(simpleLoggerAdvisor, chatMemoryAdvisor)
                .build();
    }

    /**
     * 会话记忆存储。
     */
    @Bean
    public ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder().build();
    }

    /**
     * 聊天记忆 Advisor。
     */
    @Bean
    public MessageChatMemoryAdvisor chatMemoryAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(Objects.requireNonNull(chatMemory)).build();
    }

    /**
     * 简易日志 Advisor。
     */
    @Bean
    public SimpleLoggerAdvisor simpleLoggerAdvisor() {
        return new SimpleLoggerAdvisor();
    }
}
