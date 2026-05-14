package com.blog.service.assistant;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 混合检索：将<strong>稠密向量通道</strong>与<strong>词面通道</strong>的排序做 RRF 融合，再交给 Cross-Encoder / Rerank。
 */
public final class RagHybridRetrieval {

    private RagHybridRetrieval() {}

    /**
     * Reciprocal Rank Fusion：两路各自有序列表，合并为一路候选 id 序列（分数降序，截断 cap）。
     */
    public static List<Long> rrfMerge(
            List<Long> denseRankedDesc,
            List<Long> lexicalRankedDesc,
            int rrfK,
            double denseWeight,
            double lexicalWeight,
            int cap) {
        Map<Long, Double> acc = new LinkedHashMap<>();
        for (int i = 0; i < denseRankedDesc.size(); i++) {
            long id = denseRankedDesc.get(i);
            acc.merge(id, denseWeight / (rrfK + i + 1), Double::sum);
        }
        for (int i = 0; i < lexicalRankedDesc.size(); i++) {
            long id = lexicalRankedDesc.get(i);
            acc.merge(id, lexicalWeight / (rrfK + i + 1), Double::sum);
        }
        return acc.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
                .limit(Math.max(1, cap))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }
}
