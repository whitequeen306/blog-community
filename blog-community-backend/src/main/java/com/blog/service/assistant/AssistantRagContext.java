package com.blog.service.assistant;

import java.util.Collections;
import java.util.List;

/**
 * 单次对话请求内：供 {@link AssistantRagQueryService} 将多轮用户上文纳入 Query 改写。
 */
public final class AssistantRagContext {

    private static final ThreadLocal<List<String>> PRIOR_USER_MESSAGES = new ThreadLocal<>();

    private AssistantRagContext() {}

    public static void setPriorUserMessages(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            PRIOR_USER_MESSAGES.remove();
        } else {
            PRIOR_USER_MESSAGES.set(List.copyOf(lines));
        }
    }

    public static List<String> getPriorUserMessages() {
        List<String> v = PRIOR_USER_MESSAGES.get();
        return v == null ? Collections.emptyList() : v;
    }

    public static void clear() {
        PRIOR_USER_MESSAGES.remove();
    }
}
