package com.blog.service.impl.practice.tools;

import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 练习室出题智能体可调用的联网检索工具（DashScope {@code enable_search}，与 Cursor MCP 无关）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PracticeWebSearchTools {

    private final DashScopeWebSearchClient webSearchClient;

    @Tool(description = """
            Search the web via Alibaba Cloud DashScope for up-to-date interview topics, 八股, framework releases,
            and engineering best practices. Call when the question needs factual freshness, common interview patterns,
            or you are unsure about recent versions. Do NOT call for pure logic puzzles unrelated to tech trends.""")
    public String webSearch(
            @ToolParam(description = "Short search query in Chinese or English, e.g. Java 面试 Redis 高频 2025") String query
    ) {
        if (StrUtil.isBlank(query)) {
            return "请提供非空检索关键词。";
        }
        try {
            return webSearchClient.search(query.trim());
        } catch (Exception e) {
            log.warn("[practice/web-search] tool failed query={}: {}", truncate(query, 80), e.getMessage());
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
