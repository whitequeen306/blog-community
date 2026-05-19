package com.blog.service.impl.practice.tools;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 练习室出题智能体可调用的联网检索工具（DashScope {@code enable_search}，与 Cursor MCP 无关）。
 * <p>
 * 入参须符合 {@link PracticeAgentSchemas#WEB_SEARCH_REQUEST_SCHEMA}；调用 {@link DashScopeWebSearchClient} 前经 {@link PracticeWebSearchParamValidator} 校验。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PracticeWebSearchTools {

    private final DashScopeWebSearchClient webSearchClient;

    @Tool(description = PracticeAgentSchemas.WEB_SEARCH_TOOL_DESCRIPTION)
    public String webSearch(
            @ToolParam(
                    description = """
                            检索关键词。schema: type=string, minLength=2, maxLength=120, 须含中文或英文字母。
                            示例：「Redis 双写一致性 面试 2025」「Java 虚拟线程 高频考点」
                            """,
                    required = true
            )
            String query
    ) {
        PracticeWebSearchParamValidator.ValidationResult validation = PracticeWebSearchParamValidator.validate(query);
        if (!validation.valid()) {
            log.warn("[practice/web-search] 工具参数校验未通过: {}", validation.errorMessage());
            return "【工具参数错误】" + validation.errorMessage()
                    + "\n请按 schema 重新调用 webSearch，仅传入合法 query。"
                    + "\nschema: " + PracticeAgentSchemas.WEB_SEARCH_REQUEST_SCHEMA;
        }

        String normalized = validation.normalizedQuery();
        try {
            return webSearchClient.search(normalized);
        } catch (IllegalArgumentException e) {
            log.warn("[practice/web-search] 客户端参数拒绝 query={}: {}", truncate(normalized, 80), e.getMessage());
            return "【工具参数错误】" + e.getMessage();
        } catch (Exception e) {
            log.warn("[practice/web-search] tool failed query={}: {}", truncate(normalized, 80), e.getMessage());
            return "联网检索暂时不可用：" + e.getMessage()
                    + "。请仅依据主题与已有上下文继续，勿臆造时效性表述。";
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
