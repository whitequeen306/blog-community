package com.blog.service.assistant;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

@Slf4j
@Component
@RequiredArgsConstructor
public class AssistantKnowledgeTools {

    /**
     * 当前请求的登录用户 Id（{@link AssistantRagChatService} 在调用 Agent 前后绑定/清理）。
     */
    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();

    private final AssistantRagQueryService ragQueryService;

    public static void bindUser(Long userId) {
        CURRENT_USER_ID.set(userId);
    }

    public static void clearUser() {
        CURRENT_USER_ID.remove();
    }

    static Long currentUser() {
        return CURRENT_USER_ID.get();
    }

    @Tool(description = """
            Optional retrieval over the logged-in user's uploaded documents (MySQL chunks).
            Call ONLY when the user needs facts from their uploads, asks about their notes/files/knowledge base,
            or explicitly wants answers grounded in uploaded material. Do NOT call for unrelated chit-chat or
            general knowledge that does not depend on those documents.""")
    public String searchKnowledgeBase(
            @ToolParam(description = "Short retrieval query; extract key terms from the user's question.") String query,
            @ToolParam(description = "Max passages (optional, default 5, max 12).", required = false) Integer maxPassages
    ) {
        Long uid = currentUser();
        int k = maxPassages == null ? 5 : Math.min(Math.max(maxPassages, 1), 12);
        return ragQueryService.searchForPrompt(uid, query, k);
    }
}
