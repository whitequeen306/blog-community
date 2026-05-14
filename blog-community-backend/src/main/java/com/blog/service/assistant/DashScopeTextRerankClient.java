package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.blog.config.DashScopeAssistantProperties;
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
import java.util.Comparator;
import java.util.List;

/**
 * DashScope 文本重排序；失败时由调用方回退到本地融合分。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DashScopeTextRerankClient {

    private static final String PATH = "/api/v1/services/rerank/text-rerank/text-rerank";
    /** gte-rerank 单条文档约 4k tokens，保守按字符截断 */
    private static final int DOC_CHAR_CAP = 3500;

    private final DashScopeAssistantProperties dash;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    /**
     * @param query    用户检索语句
     * @param documents 与下标顺序一致的文档正文列表
     * @param topN     返回前若干下标（按相关分从高到低）
     * @return 下标列表；任一失败返回 empty，调用方应回退
     */
    public List<Integer> rerank(String query, List<String> documents, int topN) {
        String key = dash.apiKey();
        if (StrUtil.isBlank(key) || documents == null || documents.isEmpty()) {
            return List.of();
        }
        String q = StrUtil.nullToDefault(query, "").trim();
        if (q.isEmpty()) {
            return List.of();
        }
        int n = Math.max(1, Math.min(topN, documents.size()));
        JSONObject body = new JSONObject();
        body.set("model", dash.rerankModel());
        JSONObject input = new JSONObject();
        input.set("query", q);
        JSONArray docs = new JSONArray();
        for (String d : documents) {
            String t = StrUtil.nullToDefault(d, "");
            if (t.length() > DOC_CHAR_CAP) {
                t = t.substring(0, DOC_CHAR_CAP);
            }
            docs.add(t);
        }
        input.set("documents", docs);
        body.set("input", input);
        JSONObject parameters = new JSONObject();
        parameters.set("top_n", n);
        body.set("parameters", parameters);

        String url = dash.baseUrl() + PATH;
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                log.warn("[assistant/rerank] HTTP {} body={}", resp.statusCode(), truncate(resp.body(), 600));
                return List.of();
            }
            return parseResults(resp.body(), documents.size(), n);
        } catch (Exception e) {
            log.warn("[assistant/rerank] failed: {}", e.getMessage());
            return List.of();
        }
    }

    private static List<Integer> parseResults(String jsonBody, int docCount, int topN) {
        JSONObject root = new JSONObject(jsonBody);
        if (root.containsKey("code") && root.getStr("code") != null && !"null".equalsIgnoreCase(root.getStr("code"))) {
            log.warn("[assistant/rerank] api message={}", root.getStr("message"));
            return List.of();
        }
        JSONObject output = root.getJSONObject("output");
        if (output == null) {
            return List.of();
        }
        JSONArray results = output.getJSONArray("results");
        if (results == null || results.isEmpty()) {
            return List.of();
        }
        record R(int index, double score) {}
        List<R> list = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            JSONObject row = results.getJSONObject(i);
            int idx = row.getInt("index", -1);
            if (idx < 0 || idx >= docCount) {
                continue;
            }
            double sc = row.containsKey("relevance_score") ? row.getDouble("relevance_score") : Double.NaN;
            if (Double.isNaN(sc)) {
                sc = row.getDouble("score", 0.0);
            }
            list.add(new R(idx, sc));
        }
        list.sort(Comparator.comparingDouble((R r) -> r.score).reversed());
        List<Integer> out = new ArrayList<>();
        for (R r : list) {
            if (out.size() >= topN) {
                break;
            }
            if (!out.contains(r.index)) {
                out.add(r.index);
            }
        }
        return out;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
