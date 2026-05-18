package com.blog.service.impl.practice.tools;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.blog.config.DashScopeAssistantProperties;
import com.blog.config.PracticeWebSearchProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 调用 DashScope 文本生成 API（{@code enable_search=true}），供练习室出题智能体检索面试/八股等时效资料。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DashScopeWebSearchClient {

    private static final String PATH = "/api/v1/services/aigc/text-generation/generation";

    private static final String SYSTEM_PROMPT = """
            你是技术面试出题参考资料检索助手。根据关键词联网检索，输出简洁要点列表（高频考点、常见问法、工程实践、最新表述）。
            不要编造检索未覆盖的细节；若检索结果有限，明确说明「检索结果较少」。
            """;

    private final DashScopeAssistantProperties dash;
    private final PracticeWebSearchProperties practiceWebSearch;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public String search(String query) {
        if (!practiceWebSearch.enabled()) {
            return "练习室联网检索已关闭（app.practice.web-search.enabled=false），请仅依据主题与已有上下文出题。";
        }
        String key = dash.apiKey();
        if (StrUtil.isBlank(key)) {
            throw new IllegalStateException("未配置 spring.ai.dashscope.api-key，无法联网检索");
        }
        String q = StrUtil.nullToDefault(query, "").trim();
        if (q.isEmpty()) {
            throw new IllegalArgumentException("检索关键词不能为空");
        }

        JSONObject body = new JSONObject();
        body.set("model", practiceWebSearch.model());
        JSONObject input = new JSONObject();
        JSONArray messages = new JSONArray();
        messages.add(msg("system", SYSTEM_PROMPT));
        messages.add(msg("user", "请联网检索并整理出题参考资料，关键词：" + q));
        input.set("messages", messages);
        body.set("input", input);

        JSONObject parameters = new JSONObject();
        parameters.set("enable_search", true);
        parameters.set("result_format", "message");
        parameters.set("incremental_output", false);
        JSONObject searchOptions = new JSONObject();
        searchOptions.set("enable_source", true);
        searchOptions.set("enable_citation", true);
        searchOptions.set("forced_search", true);
        parameters.set("search_options", searchOptions);
        body.set("parameters", parameters);

        int timeoutSec = practiceWebSearch.timeoutSeconds();
        String url = dash.baseUrl() + PATH;
        long t0 = System.nanoTime();
        log.info("[practice/web-search] 请求 model={} query={}", practiceWebSearch.model(), truncate(q, 120));
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSec))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                log.warn("[practice/web-search] HTTP {} body={}", resp.statusCode(), truncate(resp.body(), 800));
                throw new IllegalStateException("联网检索 HTTP " + resp.statusCode());
            }
            String parsed = parseGenerationResponse(resp.body());
            log.info("[practice/web-search] 完成 ms={} len={}",
                    (System.nanoTime() - t0) / 1_000_000L, parsed.length());
            return parsed;
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[practice/web-search] call failed: {}", e.getMessage());
            throw new IllegalStateException("调用 DashScope 联网检索失败: " + e.getMessage(), e);
        }
    }

    private static JSONObject msg(String role, String content) {
        JSONObject m = new JSONObject();
        m.set("role", role);
        m.set("content", content);
        return m;
    }

    private static String parseGenerationResponse(String jsonBody) {
        JSONObject root = new JSONObject(jsonBody);
        assertDashScopeOk(root);

        JSONObject output = root.getJSONObject("output");
        if (output == null || output.isEmpty()) {
            throw new IllegalStateException("DashScope 响应缺少 output");
        }

        String content = extractMessageContent(output);
        String citations = formatSearchResults(output.getJSONObject("search_info"));
        if (StrUtil.isBlank(content)) {
            throw new IllegalStateException("DashScope 联网检索无正文内容");
        }
        if (StrUtil.isBlank(citations)) {
            return content.trim();
        }
        return content.trim() + "\n\n【检索来源摘要】\n" + citations;
    }

    private static void assertDashScopeOk(JSONObject root) {
        if (!root.containsKey("code")) {
            return;
        }
        Object c = root.get("code");
        if (c == null) {
            return;
        }
        String cs = String.valueOf(c).trim();
        if (cs.isEmpty() || "null".equalsIgnoreCase(cs) || "200".equals(cs) || "0".equals(cs)) {
            return;
        }
        throw new IllegalStateException("DashScope 错误: " + root.getStr("message", cs));
    }

    private static String extractMessageContent(JSONObject output) {
        JSONArray choices = output.getJSONArray("choices");
        if (choices != null && !choices.isEmpty()) {
            JSONObject first = choices.getJSONObject(0);
            if (first != null) {
                JSONObject message = first.getJSONObject("message");
                if (message != null) {
                    return StrUtil.nullToDefault(message.getStr("content"), "");
                }
            }
        }
        JSONObject text = output.getJSONObject("text");
        if (text != null) {
            return StrUtil.nullToDefault(text.getStr("content"), "");
        }
        return "";
    }

    private static String formatSearchResults(JSONObject searchInfo) {
        if (searchInfo == null || searchInfo.isEmpty()) {
            return "";
        }
        JSONArray results = searchInfo.getJSONArray("search_results");
        if (results == null || results.isEmpty()) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        int limit = Math.min(results.size(), 8);
        for (int i = 0; i < limit; i++) {
            JSONObject row = results.getJSONObject(i);
            if (row == null) {
                continue;
            }
            String title = StrUtil.blankToDefault(row.getStr("title"), row.getStr("site_name"));
            String url = row.getStr("url");
            String snippet = truncate(StrUtil.blankToDefault(row.getStr("snippet"), row.getStr("content")), 200);
            if (StrUtil.isNotBlank(title) || StrUtil.isNotBlank(snippet)) {
                lines.add("- " + StrUtil.blankToDefault(title, "来源")
                        + (StrUtil.isNotBlank(url) ? " (" + url + ")" : "")
                        + (StrUtil.isNotBlank(snippet) ? "：" + snippet : ""));
            }
        }
        return String.join("\n", lines);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
