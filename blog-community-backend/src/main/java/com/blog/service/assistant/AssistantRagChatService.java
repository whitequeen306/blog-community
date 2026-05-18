package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.blog.entity.assistant.AssistantMessage;
import com.blog.entity.assistant.AssistantSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class AssistantRagChatService {

    private static final String ASSIST_AGENT = "assistant_rag_agent";

    private final ChatModel chatModel;
    private final AssistantKnowledgeTools knowledgeTools;
    private final AssistantDocumentService assistantDocumentService;
    private final AssistantSessionService assistantSessionService;

    private static final String INSTRUCTION = """
            【角色】文档助教：结合用户上传资料（可选检索）做技术讲解与答疑，中文作答。
            【何时用工具】仅在问题明显依赖「用户已上传资料」中的事实、或用户明确要求根据笔记/文档/知识库回答时，再调用 searchKnowledgeBase。
            【何时不用工具】日常闲聊、通用编程/概念解释、与上传资料无关的问题，直接作答，不要为检索而检索。
            【调用工具后】结合检索摘要用中文作答；引用处可标注 doc / chunk；不得编造检索中不存在的关键事实；检索为空时如实说明。
            【上下文】用户消息开头会附带「当前账号文档状态」摘要；须以其为准，不得与摘要矛盾。
            【多轮对话】你还会收到「历史对话摘录」；请保持指代一致，不要无故遗忘用户前文已说明的信息。

            【输出格式 — 必须遵守】
            - 语气：专业、简洁，像同事讲解，不要营销腔或「欢迎随时告诉我」式套话收尾。
            - 禁止 emoji 与装饰符号（如 ✅ 📌 🔍 💡 👇 等）。
            - 禁止 Markdown 标题语法（不要用 #、##、### 开头）；小节用「一、二、三、」或单行【小标题】。
            - 少用 ** 粗体；需要强调时用「关键词」即可，避免满屏星号。
            - 禁止水平分割线（不要用 ---）。
            - 列表优先用「1. 2. 3.」；子项用「·」或缩进，避免多层 * 嵌套列表。
            - 表格仅在对比项多时使用，且不超过 4 列；否则用分点说明。
            - 代码、命令、模型名用行内反引号；多行示例用缩进或简短代码块，不要冗长。
            - 结构建议：首句直接回答问题 → 分点展开（每点 1～3 句）→ 可选「延伸」1～2 条；控制篇幅，避免重复题目原文。
            """;

    public AssistantRagChatService(
            @Qualifier("dashScopeChatModel") ChatModel chatModel,
            AssistantKnowledgeTools knowledgeTools,
            AssistantDocumentService assistantDocumentService,
            AssistantSessionService assistantSessionService
    ) {
        this.chatModel = chatModel;
        this.knowledgeTools = knowledgeTools;
        this.assistantDocumentService = assistantDocumentService;
        this.assistantSessionService = assistantSessionService;
    }

    public record ChatResult(String answer, Long sessionId) {}

    public ChatResult chat(Long userId, Long sessionId, String userMessage) throws GraphRunnerException {
        String cleaned = StrUtil.blankToDefault(userMessage, "").trim();
        AssistantSession session;
        if (sessionId == null) {
            session = assistantSessionService.createSession(userId, "新对话");
            sessionId = session.getId();
        } else {
            session = assistantSessionService.ownedSession(userId, sessionId);
            if (session == null) {
                throw new IllegalArgumentException("会话不存在或无权访问");
            }
        }

        List<AssistantMessage> prior = assistantSessionService.listMessagesAsc(userId, sessionId);
        List<String> priorUserLines = prior.stream()
                .filter(m -> "user".equals(m.getRole()))
                .map(AssistantMessage::getContent)
                .map(c -> StrUtil.blankToDefault(c, "").trim())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());

        assistantSessionService.appendMessage(userId, sessionId, "user", cleaned);
        assistantSessionService.touchSessionTitleIfDefault(userId, sessionId, cleaned);

        String inventory = assistantDocumentService.buildRetrievalInventoryHint(userId);
        String historyBlock = buildHistoryBlock(prior);
        String agentInput = inventory
                + (historyBlock.isEmpty() ? "" : "\n\n" + historyBlock)
                + "\n\n【当前用户消息】\n"
                + cleaned;

        AssistantKnowledgeTools.bindUser(userId);
        AssistantRagContext.setPriorUserMessages(priorUserLines);
        try {
            ReactAgent agent = ReactAgent.builder()
                    .name(ASSIST_AGENT)
                    .model(chatModel)
                    .chatOptions(DashScopeChatOptions.builder()
                            .model("qwen-plus")
                            .temperature(0.25)
                            .maxToken(Integer.valueOf(6144))
                            .build())
                    .instruction(INSTRUCTION)
                    .methodTools(knowledgeTools)
                    .enableLogging(true)
                    .build();
            RunnableConfig cfg = RunnableConfig.builder()
                    .threadId("assistant-session-" + sessionId)
                    .build();
            org.springframework.ai.chat.messages.AssistantMessage aiMsg = agent.call(agentInput, cfg);
            String text = StrUtil.blankToDefault(aiMsg != null ? aiMsg.getText() : "", "").trim();
            assistantSessionService.appendMessage(userId, sessionId, "assistant", text);
            return new ChatResult(text, sessionId);
        } finally {
            AssistantRagContext.clear();
            AssistantKnowledgeTools.clearUser();
        }
    }

    private static String buildHistoryBlock(List<AssistantMessage> prior) {
        if (prior == null || prior.isEmpty()) {
            return "";
        }
        int maxPairs = 12;
        List<String> lines = new ArrayList<>();
        int pairs = 0;
        for (AssistantMessage m : prior) {
            if (pairs >= maxPairs) {
                break;
            }
            String role = m.getRole();
            String content = StrUtil.blankToDefault(m.getContent(), "").trim();
            if (content.isEmpty()) {
                continue;
            }
            if ("user".equals(role)) {
                lines.add("用户：" + truncate(content, 800));
                pairs++;
            } else if ("assistant".equals(role)) {
                lines.add("助手：" + truncate(content, 1200));
            }
        }
        if (lines.isEmpty()) {
            return "";
        }
        return "【历史对话摘录（按时间顺序，供理解指代与上下文）】\n" + String.join("\n", lines);
    }

    private static String truncate(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max) + "…";
    }
}
