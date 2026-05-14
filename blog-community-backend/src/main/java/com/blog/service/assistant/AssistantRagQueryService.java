package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.config.RagRetrievalProperties;
import com.blog.entity.assistant.AssistantChunk;
import com.blog.entity.assistant.AssistantDocument;
import com.blog.mapper.assistant.AssistantChunkMapper;
import com.blog.mapper.assistant.AssistantDocumentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 助教知识检索：多查询扩展 + <strong>混合检索</strong>（Milvus 稠密多路粗召回 + 词面全通道排序）+
 * <strong>RRF 融合</strong> + DashScope <strong>Rerank</strong>（失败则回退 RRF 序）；无向量时走词面序再 Rerank。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AssistantRagQueryService {

    private final AssistantDocumentMapper assistantDocumentMapper;
    private final AssistantChunkMapper assistantChunkMapper;
    private final AssistantMilvusStore milvusStore;
    private final RagEmbeddingClient ragEmbeddingClient;
    private final RagRetrievalProperties retrievalProperties;
    private final RagQueryRewriteService queryRewriteService;
    private final DashScopeTextRerankClient dashScopeTextRerankClient;

    /** 供 {@code @Tool} 调用：组装可喂给模型的短上下文。 */
    public String searchForPrompt(Long userId, String query, int topK) {
        if (userId == null) {
            return "（系统：未识别用户，无法检索私有文档。）";
        }
        String normalized = query == null ? "" : query.trim();
        if (normalized.isEmpty()) {
            return "（无检索关键词。）";
        }
        List<AssistantDocument> docs = assistantDocumentMapper.selectList(new LambdaQueryWrapper<AssistantDocument>()
                .eq(AssistantDocument::getUserId, userId)
                .eq(AssistantDocument::getStatus, "ready"));
        if (docs.isEmpty()) {
            return "（知识库暂无可用文档或未解析完成。）";
        }
        Set<Long> docIds = docs.stream().map(AssistantDocument::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        List<AssistantChunk> allChunks = assistantChunkMapper.selectList(new LambdaQueryWrapper<AssistantChunk>()
                .in(AssistantChunk::getDocumentId, docIds));

        List<String> priorUser = AssistantRagContext.getPriorUserMessages();
        List<String> variants = queryRewriteService.buildRetrievalQueries(normalized, priorUser);
        String fusedLex = queryRewriteService.fusedLexicalQuery(variants);

        int coarseK = Math.max(20, retrievalProperties.getCoarseTopK());
        int mergeCap = Math.max(coarseK, retrievalProperties.getCoarseMergeCap());
        int finalK = Math.max(1, Math.min(topK > 0 ? topK : retrievalProperties.getFinalTopK(), retrievalProperties.getFinalTopK()));
        int lexTopL = Math.max(retrievalProperties.getLexicalPoolTopL(), finalK);

        Map<Long, Float> bestVec = new LinkedHashMap<>();
        if (milvusStore.isEnabled()) {
            for (String v : variants) {
                if (StrUtil.isBlank(v)) {
                    continue;
                }
                List<Float> qv = ragEmbeddingClient.embed(v);
                Map<Long, Float> part = milvusStore.search(userId, qv, coarseK);
                for (Map.Entry<Long, Float> e : part.entrySet()) {
                    bestVec.merge(e.getKey(), e.getValue(), Math::max);
                }
            }
        }

        List<Long> denseOrdered = bestVec.entrySet().stream()
                .sorted(Map.Entry.<Long, Float>comparingByValue().reversed())
                .limit(mergeCap)
                .map(Map.Entry::getKey)
                .toList();

        List<Long> lexOrdered = buildLexicalRankedIds(
                allChunks,
                fusedLex,
                lexTopL,
                retrievalProperties.getLexicalFastFilterChunkThreshold());

        List<Long> hybridIds;
        if (denseOrdered.isEmpty()) {
            hybridIds = lexOrdered.stream().limit(mergeCap).toList();
        } else if (lexOrdered.isEmpty()) {
            hybridIds = denseOrdered;
        } else {
            hybridIds = RagHybridRetrieval.rrfMerge(
                    denseOrdered,
                    lexOrdered,
                    Math.max(1, retrievalProperties.getRrfK()),
                    retrievalProperties.getHybridDenseRrfWeight(),
                    retrievalProperties.getHybridLexicalRrfWeight(),
                    mergeCap);
        }

        Map<Long, AssistantChunk> byId = allChunks.stream()
                .filter(c -> c.getId() != null)
                .collect(Collectors.toMap(AssistantChunk::getId, c -> c, (a, b) -> a));

        List<AssistantChunk> pool = hybridIds.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .toList();

        List<AssistantChunk> ranked;
        if (!pool.isEmpty()) {
            ranked = applyCrossRerank(pool, normalized, finalK);
        } else {
            ranked = lexicalFallback(normalized, allChunks, finalK);
        }

        if (ranked.isEmpty()) {
            ranked = allChunks.stream().limit(Math.max(5, finalK)).toList();
        }

        StringBuilder sb = new StringBuilder();
        sb.append("【检索摘录】以下为与您问题相关的正文片段（可能不完整）：\n");
        int seq = 1;
        for (AssistantChunk c : ranked) {
            sb.append(seq++).append(". (doc=").append(c.getDocumentId()).append(", ix=").append(c.getChunkIndex()).append(")\n");
            sb.append(truncate(nullToEmpty(c.getChunkText()), 1200)).append("\n\n");
        }
        return sb.toString().trim();
    }

    private record LexScored(long id, double score) {}

    /**
     * 词面通道：对块打分后取 Top-L，作为与向量路互补的「稀疏」召回（非倒排索引，但覆盖向量漏召的精确词匹配）。
     */
    private List<Long> buildLexicalRankedIds(
            List<AssistantChunk> allChunks,
            String fusedLex,
            int topL,
            int fastFilterThreshold) {
        boolean useGate = allChunks.size() > Math.max(0, fastFilterThreshold);
        List<LexScored> scored = new ArrayList<>();
        for (AssistantChunk ch : allChunks) {
            Long id = ch.getId();
            if (id == null) {
                continue;
            }
            String text = nullToEmpty(ch.getChunkText());
            if (useGate && !quickLexicalGate(fusedLex, text)) {
                continue;
            }
            double s = RagLexicalScorer.score(fusedLex, text);
            scored.add(new LexScored(id, s));
        }
        if (scored.isEmpty()) {
            int cap = Math.min(3000, allChunks.size());
            for (int i = 0; i < cap; i++) {
                AssistantChunk ch = allChunks.get(i);
                if (ch.getId() == null) {
                    continue;
                }
                scored.add(new LexScored(ch.getId(), RagLexicalScorer.score(fusedLex, nullToEmpty(ch.getChunkText()))));
            }
        }
        scored.sort(Comparator.comparingDouble((LexScored x) -> x.score).reversed().thenComparingLong(x -> x.id));
        return scored.stream().limit(Math.max(1, topL)).map(LexScored::id).toList();
    }

    /** 词面快筛：拉丁词 ≥2 字符子串命中，或查询压缩串的 2-gram 命中（覆盖中文等无空格场景）。 */
    private static boolean quickLexicalGate(String fusedLex, String chunkText) {
        if (StrUtil.isBlank(fusedLex)) {
            return true;
        }
        if (chunkText == null || chunkText.isEmpty()) {
            return false;
        }
        String fl = fusedLex.toLowerCase(Locale.ROOT);
        String tt = chunkText.toLowerCase(Locale.ROOT);
        if (tt.length() > 12000) {
            tt = tt.substring(0, 12000);
        }
        for (String w : fl.split("[^\\p{L}\\p{N}]+")) {
            if (w.length() >= 2 && tt.contains(w)) {
                return true;
            }
        }
        String compact = fl.replaceAll("\\s+", "");
        if (compact.length() < 2) {
            return true;
        }
        int scan = Math.min(compact.length(), 200);
        for (int i = 0; i + 2 <= scan; i++) {
            if (tt.contains(compact.substring(i, i + 2))) {
                return true;
            }
        }
        return false;
    }

    private List<AssistantChunk> applyCrossRerank(List<AssistantChunk> hybridOrdered, String primaryQuery, int finalK) {
        int rerankCap = Math.min(64, hybridOrdered.size());
        List<AssistantChunk> rerankPool = hybridOrdered.stream().limit(rerankCap).toList();
        List<String> docTexts = rerankPool.stream()
                .map(c -> truncate(nullToEmpty(c.getChunkText()), 3500))
                .toList();
        List<Integer> order = dashScopeTextRerankClient.rerank(primaryQuery, docTexts, finalK);
        if (!order.isEmpty()) {
            List<AssistantChunk> out = new ArrayList<>();
            for (Integer idx : order) {
                if (idx != null && idx >= 0 && idx < rerankPool.size()) {
                    out.add(rerankPool.get(idx));
                }
            }
            if (!out.isEmpty()) {
                return out.stream().limit(finalK).toList();
            }
        }
        return hybridOrdered.stream().limit(finalK).toList();
    }

    private static List<AssistantChunk> lexicalFallback(String normalized, List<AssistantChunk> chunks, int finalK) {
        List<String> tokens = tokenize(normalized);
        List<AssistantChunk> hits = chunks.stream()
                .filter(ch -> tokensMatch(nullToEmpty(ch.getChunkText()), tokens))
                .limit(finalK)
                .toList();
        if (hits.isEmpty()) {
            return chunks.stream().limit(finalK).toList();
        }
        return hits;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String truncate(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max) + "...(截断)";
    }

    private static List<String> tokenize(String normalized) {
        String s = normalized.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String t : s.split("[^\\p{L}\\p{N}]+")) {
            if (t.length() >= 2) {
                out.add(t);
            }
        }
        return out;
    }

    private static boolean tokensMatch(String text, List<String> tokens) {
        if (tokens.isEmpty()) {
            return false;
        }
        String low = text.toLowerCase(Locale.ROOT);
        for (String t : tokens) {
            if (low.contains(t)) {
                return true;
            }
        }
        return false;
    }
}
