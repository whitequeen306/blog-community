package com.blog.service.impl.practice;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.entity.practice.CorpusChunk;
import com.blog.mapper.practice.CorpusChunkMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class MilvusRetrievalService {
    private final CorpusChunkMapper corpusChunkMapper;
    private final ObjectProvider<VectorStore> vectorStoreProvider;

    public List<PracticeChunkHit> search(String topic, String difficulty, int topK) {
        boolean vectorBeanPresent = vectorStoreProvider.getIfAvailable() != null;
        log.info("[practice-rag] 出题检索 topic=\"{}\" difficulty=\"{}\" topK={} vectorStoreAvailable={}",
                topic, difficulty, topK, vectorBeanPresent);

        List<PracticeChunkHit> hits = searchFromVectorStore(topic, topK);
        if (!CollectionUtils.isEmpty(hits)) {
            log.info("[practice-rag] 向量检索命中 {} 条（Milvus/Spring AI VectorStore）", hits.size());
            logPreview(topic, hits);
            return hits;
        }

        log.info("[practice-rag] 向量检索无结果或未启用 VectorStore，改用 MySQL 语料分片兜底");
        hits = searchFallback(topic, difficulty, topK);
        log.info("[practice-rag] DB 兜底命中 {} 条", hits.size());
        logPreview(topic, hits);
        return hits;
    }

    /** 每条只打一句预览，方便确认是否真的检索到语料（避免刷屏过长正文）。 */
    private void logPreview(String topic, List<PracticeChunkHit> hits) {
        if (CollectionUtils.isEmpty(hits)) {
            log.info("[practice-rag] 预览：无任何片段（主题仍可作为出题依据） topic=\"{}\"", topic);
            return;
        }
        int max = Math.min(3, hits.size());
        for (int i = 0; i < max; i++) {
            PracticeChunkHit h = hits.get(i);
            String text = h.getContent();
            String preview = text == null ? "" : text.replace('\n', ' ');
            if (preview.length() > 120) {
                preview = preview.substring(0, 120) + "…";
            }
            log.info("[practice-rag] 片段[{}/{}] chunkId={} docId={} preview=\"{}\"",
                    i + 1, hits.size(), h.getChunkId(), h.getDocumentId(), preview);
        }
        if (hits.size() > max) {
            log.info("[practice-rag] … 另有 {} 条未展开预览", hits.size() - max);
        }
    }

    public void indexChunk(CorpusChunk chunk) {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null || chunk == null || !StringUtils.hasText(chunk.getChunkText())) return;
        try {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("chunkId", chunk.getId());
            metadata.put("documentId", chunk.getDocumentId());
            metadata.put("difficultyHint", chunk.getDifficultyHint());
            metadata.put("topicTags", chunk.getTopicTags());
            metadata.put("isActive", true);
            vectorStore.add(List.of(new Document(chunk.getChunkText(), metadata)));
        } catch (Exception e) {
            log.warn("index chunk to vector store failed: {}", e.getMessage());
        }
    }

    private List<PracticeChunkHit> searchFromVectorStore(String query, int topK) {
        if (!StringUtils.hasText(query)) return List.of();
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) return List.of();
        try {
            SearchRequest request = SearchRequest.builder()
                    .query(query)
                    .topK(Math.max(1, topK))
                    .build();
            List<Document> docs = vectorStore.similaritySearch(request);
            if (CollectionUtils.isEmpty(docs)) return List.of();
            List<PracticeChunkHit> out = new ArrayList<>(docs.size());
            for (Document doc : docs) {
                Map<String, Object> metadata = doc.getMetadata();
                out.add(new PracticeChunkHit(
                        parseLong(metadata == null ? null : metadata.get("chunkId")),
                        parseLong(metadata == null ? null : metadata.get("documentId")),
                        doc.getText(), 1D));
            }
            return out;
        } catch (Exception e) {
            log.warn("vector store retrieval failed, fallback db", e);
            return List.of();
        }
    }

    private List<PracticeChunkHit> searchFallback(String topic, String difficulty, int topK) {
        LambdaQueryWrapper<CorpusChunk> qw = new LambdaQueryWrapper<CorpusChunk>()
                .eq(CorpusChunk::getIsDeleted, 0)
                .orderByAsc(CorpusChunk::getId)
                .last("limit " + Math.max(1, topK));
        if (StringUtils.hasText(difficulty)) {
            qw.and(w -> w.isNull(CorpusChunk::getDifficultyHint).or().eq(CorpusChunk::getDifficultyHint, difficulty));
        }
        if (StringUtils.hasText(topic)) {
            qw.and(w -> w.like(CorpusChunk::getTopicTags, topic).or().like(CorpusChunk::getChunkText, topic));
        }
        List<CorpusChunk> chunks = corpusChunkMapper.selectList(qw);
        if (CollectionUtils.isEmpty(chunks)) return List.of();
        List<PracticeChunkHit> out = new ArrayList<>(chunks.size());
        for (CorpusChunk item : chunks) {
            out.add(new PracticeChunkHit(item.getId(), item.getDocumentId(), item.getChunkText(), 0.5D));
        }
        return out;
    }

    private Long parseLong(Object v) {
        if (v == null) return null;
        try {
            return Long.valueOf(String.valueOf(v));
        } catch (Exception ignored) {
            return null;
        }
    }
}
