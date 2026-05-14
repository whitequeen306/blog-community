package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.blog.entity.FileResource;
import com.blog.entity.assistant.AssistantChunk;
import com.blog.entity.assistant.AssistantDocument;
import com.blog.mapper.assistant.AssistantChunkMapper;
import com.blog.mapper.assistant.AssistantDocumentMapper;
import com.blog.service.FileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssistantDocumentService {

    private static final String MD_ONLY_MSG =
            "助教知识库仅支持 Markdown（.md）文档。请将内容整理为 UTF-8 编码的 .md 文件后再上传。";

    private final FileService fileService;
    private final AssistantDocumentMapper assistantDocumentMapper;
    private final AssistantChunkMapper assistantChunkMapper;
    private final AssistantMilvusStore milvusStore;
    private final RagEmbeddingClient ragEmbeddingClient;

    @Transactional(rollbackFor = Exception.class)
    public AssistantDocument ingestUpload(Long userId, MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("文件不能为空");
        }
        String original = StrUtil.blankToDefault(file.getOriginalFilename(), "");
        if (!isMarkdownFilename(original)) {
            throw new IllegalArgumentException(MD_ONLY_MSG);
        }
        FileResource resource = fileService.uploadFile(file, userId, "assistant-rag");
        if (!isMarkdownFilename(StrUtil.blankToDefault(resource.getOriginName(), original))) {
            throw new IllegalArgumentException(MD_ONLY_MSG);
        }
        AssistantDocument doc = new AssistantDocument();
        doc.setUserId(userId);
        doc.setFileId(resource.getId());
        doc.setOriginName(StrUtil.blankToDefault(resource.getOriginName(), "upload.md"));
        doc.setMimeType(resource.getContentType());
        doc.setStatus("processing");
        doc.setCreateTime(LocalDateTime.now());
        assistantDocumentMapper.insert(doc);
        try {
            ingestFromStoredFile(doc, resource);
            AssistantDocument ok = new AssistantDocument();
            ok.setId(doc.getId());
            ok.setStatus("ready");
            assistantDocumentMapper.updateById(ok);
            doc.setStatus("ready");
        } catch (Exception ex) {
            log.warn("[assistant/rag] ingest failed docId={} reason={}", doc.getId(), ex.getMessage());
            AssistantDocument fail = new AssistantDocument();
            fail.setId(doc.getId());
            fail.setStatus("failed");
            assistantDocumentMapper.updateById(fail);
            doc.setStatus("failed");
        }
        return doc;
    }

    private static boolean isMarkdownFilename(String name) {
        String n = StrUtil.blankToDefault(name, "").toLowerCase(Locale.ROOT);
        return n.endsWith(".md") || n.endsWith(".markdown");
    }

    /**
     * 拼入用户消息前：让模型知道服务端是否已有可检索文档，避免谎称「未收到上传」。
     */
    public String buildRetrievalInventoryHint(Long userId) {
        if (userId == null) {
            return "【当前账号的文档状态】未登录，无法检索私有文档。";
        }
        List<AssistantDocument> ready = assistantDocumentMapper.selectList(new LambdaQueryWrapper<AssistantDocument>()
                .eq(AssistantDocument::getUserId, userId)
                .eq(AssistantDocument::getStatus, "ready")
                .orderByDesc(AssistantDocument::getCreateTime)
                .last("LIMIT 24"));
        if (ready.isEmpty()) {
            long proc = assistantDocumentMapper.selectCount(new LambdaQueryWrapper<AssistantDocument>()
                    .eq(AssistantDocument::getUserId, userId)
                    .eq(AssistantDocument::getStatus, "processing"));
            long failed = assistantDocumentMapper.selectCount(new LambdaQueryWrapper<AssistantDocument>()
                    .eq(AssistantDocument::getUserId, userId)
                    .eq(AssistantDocument::getStatus, "failed"));
            StringBuilder sb = new StringBuilder();
            sb.append("【当前账号的文档状态】没有「已就绪」可供检索的文档。");
            if (proc > 0) {
                sb.append(" 有 ").append(proc).append(" 份正在解析中，请用户稍后再试。");
            }
            if (failed > 0) {
                sb.append(" 有 ").append(failed).append(" 份解析失败（请使用 UTF-8 的 Markdown .md 文件）。");
            }
            return sb.toString();
        }
        String names = ready.stream()
                .map(AssistantDocument::getOriginName)
                .map(n -> "《" + StrUtil.blankToDefault(n, "未命名") + "》")
                .collect(Collectors.joining("、"));
        return "【当前账号可调用的知识库】已有 " + ready.size() + " 份 Markdown 文档已入库：" + names
                + "。只要用户问题可能与这些资料有关（如错题、题目、笔记要点），必须先调用工具 searchKnowledgeBase"
                + "（query 为简短检索词；若第一次摘录不够可再调一次换关键词）。"
                + "严禁回答「系统未传递文件」「我看不到上传内容」——正文已在服务端分块索引中。";
    }

    private void ingestFromStoredFile(AssistantDocument doc, FileResource resource) throws Exception {
        String text = readMarkdownUtf8(resource);
        if (StrUtil.isBlank(text)) {
            throw new IllegalStateException("无法解析为非空 Markdown 文本内容");
        }
        List<String> pieces = MarkdownChunker.chunk(text);
        if (pieces.isEmpty()) {
            throw new IllegalStateException("分块结果为空");
        }
        List<List<Float>> vectors = ragEmbeddingClient.embedDocuments(pieces);
        if (vectors.size() != pieces.size()) {
            throw new IllegalStateException("向量条数与分块数不一致");
        }
        Long uid = doc.getUserId();
        milvusStore.deleteByDocument(uid, doc.getId());
        assistantChunkMapper.delete(new LambdaQueryWrapper<AssistantChunk>().eq(AssistantChunk::getDocumentId, doc.getId()));
        String collName = milvusStore.collectionName();
        for (int ix = 0; ix < pieces.size(); ix++) {
            String piece = pieces.get(ix);
            List<Float> embedding = vectors.get(ix);
            AssistantChunk chunk = new AssistantChunk();
            chunk.setDocumentId(doc.getId());
            chunk.setChunkIndex(ix);
            chunk.setChunkText(piece);
            chunk.setMilvusCollection(collName);
            chunk.setCreateTime(LocalDateTime.now());
            assistantChunkMapper.insert(chunk);
            chunk.setMilvusVectorId(String.valueOf(chunk.getId()));
            assistantChunkMapper.updateById(chunk);
            milvusStore.upsertChunk(chunk.getId(), uid, doc.getId(), ix, embedding);
        }
    }

    private String readMarkdownUtf8(FileResource resource) throws Exception {
        String name = StrUtil.blankToDefault(resource.getOriginName(), "").toLowerCase(Locale.ROOT);
        if (!name.endsWith(".md") && !name.endsWith(".markdown")) {
            throw new IllegalStateException(MD_ONLY_MSG);
        }
        try (InputStream is = Objects.requireNonNull(fileService.getObjectStream(resource));
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }

    public Page<AssistantDocument> pageMyDocuments(Long userId, Long page, Long size) {
        long p = page == null || page < 1 ? 1 : page;
        long s = size == null ? 10 : Math.min(Math.max(size, 1), 50);
        Page<AssistantDocument> pager = new Page<>(p, s);
        return assistantDocumentMapper.selectPage(pager, new LambdaQueryWrapper<AssistantDocument>()
                .eq(AssistantDocument::getUserId, userId)
                .orderByDesc(AssistantDocument::getCreateTime));
    }

    public AssistantDocument ownedDocument(Long uid, Long docId) {
        if (docId == null) return null;
        AssistantDocument d = assistantDocumentMapper.selectById(docId);
        if (d == null || !Objects.equals(d.getUserId(), uid)) {
            return null;
        }
        return d;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean deleteOwned(Long uid, Long docId) {
        AssistantDocument doc = ownedDocument(uid, docId);
        if (doc == null) {
            return false;
        }
        milvusStore.deleteByDocument(uid, docId);
        assistantChunkMapper.delete(new LambdaQueryWrapper<AssistantChunk>().eq(AssistantChunk::getDocumentId, docId));
        if (doc.getFileId() != null) {
            fileService.deleteStoredFileForUploader(doc.getFileId(), uid);
        }
        assistantDocumentMapper.deleteById(docId);
        return true;
    }
}
