package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.blog.config.DashScopeAssistantProperties;
import com.blog.config.RagMilvusProperties;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 调用 DashScope 文本向量 API，与 {@code spring.ai.dashscope} 共用 Key / Base URL；
 * 向量维度与 {@link RagMilvusProperties#getVectorDim()} 一致（请求里 {@code parameters.dimension}）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DashScopeRagEmbeddingClient implements RagEmbeddingClient {

    private static final String PATH = "/api/v1/services/embeddings/text-embedding/text-embedding";
    private static final int MAX_BATCH = 10;

    private final DashScopeAssistantProperties dash;
    private final RagMilvusProperties milvusProperties;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Override
    public List<Float> embed(String text) {
        long t0 = System.nanoTime();
        log.debug("[assistant/rag] DashScope embedding 单条 query model={}", dash.embeddingModel());
        List<List<Float>> rows = embedBatch(List.of(StrUtil.nullToDefault(text, "")), "query");
        log.debug("[assistant/rag] DashScope embedding 单条 query 完成 ms={}", (System.nanoTime() - t0) / 1_000_000L);
        if (rows.isEmpty()) {
            return List.of();
        }
        return rows.get(0);
    }

    @Override
    public List<List<Float>> embedDocuments(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        List<List<Float>> all = new ArrayList<>();
        int total = texts.size();
        for (int i = 0; i < texts.size(); i += MAX_BATCH) {
            int end = Math.min(texts.size(), i + MAX_BATCH);
            long t0 = System.nanoTime();
            log.info("[assistant/rag] DashScope embedding 请求 batch={}..{} of {} textType=document model={}",
                    i + 1, end, total, dash.embeddingModel());
            all.addAll(embedBatch(texts.subList(i, end), "document"));
            log.info("[assistant/rag] DashScope embedding 响应 batch={}..{} ms={}", i + 1, end, (System.nanoTime() - t0) / 1_000_000L);
        }
        return all;
    }

    private List<List<Float>> embedBatch(List<String> texts, String textType) {
        String key = dash.apiKey();
        if (StrUtil.isBlank(key)) {
            throw new IllegalStateException("未配置 spring.ai.dashscope.api-key，无法生成向量");
        }
        int dim = Math.max(8, milvusProperties.getVectorDim());
        JSONObject body = new JSONObject();
        body.set("model", dash.embeddingModel());
        JSONObject input = new JSONObject();
        JSONArray arr = new JSONArray();
        for (String t : texts) {
            arr.add(StrUtil.nullToDefault(t, ""));
        }
        input.set("texts", arr);
        body.set("input", input);
        JSONObject parameters = new JSONObject();
        parameters.set("dimension", dim);
        parameters.set("output_type", "dense");
        if (StrUtil.isNotBlank(textType)) {
            parameters.set("text_type", textType);
        }
        body.set("parameters", parameters);

        String url = dash.baseUrl() + PATH;
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(120))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                log.warn("[assistant/embedding] HTTP {} body={}", resp.statusCode(), truncate(resp.body(), 800));
                throw new IllegalStateException("向量服务返回 HTTP " + resp.statusCode());
            }
            return parseEmbeddings(resp.body(), texts.size(), dim);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[assistant/embedding] call failed: {}", e.getMessage());
            throw new IllegalStateException("调用 DashScope 向量接口失败: " + e.getMessage(), e);
        }
    }

    private static List<List<Float>> parseEmbeddings(String jsonBody, int expectedCount, int expectedDim) {
        JSONObject root = new JSONObject(jsonBody);
        if (root.containsKey("code")) {
            Object c = root.get("code");
            if (c != null) {
                String cs = String.valueOf(c).trim();
                if (!cs.isEmpty() && !"null".equalsIgnoreCase(cs) && !"200".equals(cs) && !"0".equals(cs)) {
                    throw new IllegalStateException("DashScope 向量错误: " + root.getStr("message", cs));
                }
            }
        }
        JSONObject output = root.getJSONObject("output");
        if (output == null || output.isEmpty()) {
            throw new IllegalStateException("DashScope 向量响应缺少 output: " + truncate(root.getStr("message", ""), 400));
        }
        JSONArray embeddings = output.getJSONArray("embeddings");
        if (embeddings == null || embeddings.isEmpty()) {
            throw new IllegalStateException("DashScope 向量响应无 embeddings");
        }
        record Item(int textIndex, List<Float> vec) {}
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < embeddings.size(); i++) {
            JSONObject row = embeddings.getJSONObject(i);
            JSONArray emb = row.getJSONArray("embedding");
            if (emb == null || emb.isEmpty()) {
                continue;
            }
            List<Float> vec = new ArrayList<>(emb.size());
            for (int j = 0; j < emb.size(); j++) {
                vec.add(emb.getFloat(j));
            }
            if (vec.size() != expectedDim) {
                throw new IllegalStateException("向量维度 " + vec.size() + " 与 Milvus 配置 " + expectedDim + " 不一致，请检查 app.rag.milvus.vector-dim");
            }
            int ti = row.getInt("text_index", i);
            items.add(new Item(ti, RagVectorUtils.l2Normalize(vec)));
        }
        items.sort(Comparator.comparingInt(Item::textIndex));
        if (items.size() < expectedCount) {
            throw new IllegalStateException("DashScope 返回向量条数不足: " + items.size() + " / " + expectedCount);
        }
        List<List<Float>> ordered = new ArrayList<>(Collections.nCopies(expectedCount, null));
        for (Item it : items) {
            if (it.textIndex >= 0 && it.textIndex < expectedCount) {
                ordered.set(it.textIndex, it.vec);
            }
        }
        for (int i = 0; i < expectedCount; i++) {
            if (ordered.get(i) == null) {
                throw new IllegalStateException("DashScope 向量缺少 text_index=" + i);
            }
        }
        return ordered;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
