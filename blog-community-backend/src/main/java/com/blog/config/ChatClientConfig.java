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

/** ChatClient、记忆与日志 Advisor 配置。 */
@Configuration
public class ChatClientConfig {
    private static final String SYSTEM_PROMPT = """
            你是暗房博客社区的智能客服助手。
            回答风格：简洁、准确、中文优先。
            当问题涉及实时数据（如“最火/热门作者、最热文章、阅读最高、分类推荐、最新文章”）时：
            1) 必须先调用工具拿数据；
            2) 如果工具未返回有效结果，必须明确回复“当前无法获取实时数据，请稍后重试”，禁止猜测。
            回答尽量短句，优先给结论，再给必要说明。
            """;

    /** 主 ChatClient：挂系统提示、日志与记忆 Advisor，并注册工具。 */
    @Bean
    public ChatClient blogChatClient(
            ChatClient.Builder builder,
            MessageChatMemoryAdvisor chatMemoryAdvisor,
            SimpleLoggerAdvisor simpleLoggerAdvisor,
            ChatTools chatTools
    ) {
        return builder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(simpleLoggerAdvisor, chatMemoryAdvisor)
                .defaultTools(chatTools)
                .build();
    }

    /** 会话记忆存储：使用滑动窗口记忆最近消息。 */
    @Bean
    public ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder().build();
    }

    /** 记忆 Advisor：把会话历史注入模型上下文并写回记忆。 */
    @Bean
    public MessageChatMemoryAdvisor chatMemoryAdvisor(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(Objects.requireNonNull(chatMemory)).build();
    }

    /** 日志 Advisor：记录 AI 请求/响应摘要，便于排查。 */
    @Bean
    public SimpleLoggerAdvisor simpleLoggerAdvisor() {
        return new SimpleLoggerAdvisor();
    }
}
