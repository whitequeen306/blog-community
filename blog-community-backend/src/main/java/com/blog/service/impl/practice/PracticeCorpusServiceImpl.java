package com.blog.service.impl.practice;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.dto.Result;
import com.blog.dto.practice.PracticeCorpusIngestDTO;
import com.blog.entity.FileResource;
import com.blog.entity.practice.CorpusChunk;
import com.blog.entity.practice.CorpusDocument;
import com.blog.mapper.practice.CorpusChunkMapper;
import com.blog.mapper.practice.CorpusDocumentMapper;
import com.blog.service.FileService;
import com.blog.service.PracticeCorpusService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PracticeCorpusServiceImpl implements PracticeCorpusService {
    private final FileService fileService;
    private final CorpusDocumentMapper corpusDocumentMapper;
    private final CorpusChunkMapper corpusChunkMapper;
    private final CorpusChunkingService chunkingService;
    private final MilvusRetrievalService milvusRetrievalService;

    @Override
    @Transactional
    public Result<Object> ingest(PracticeCorpusIngestDTO dto) {
        FileResource file = fileService.getFileById(dto.getSourceFileId());
        if (file == null) return Result.error(404, "语料文件不存在");
        try (InputStream is = fileService.getObjectStream(file)) {
            if (is == null) return Result.error(404, "语料文件不存在");
            String text = readText(is);
            if (!StringUtils.hasText(text)) return Result.error(400, "语料内容为空");
            return ingestText(dto.getTitle().trim(), dto.getSourceFileId(), text, false);
        } catch (Exception e) {
            return Result.error(500, "语料读取失败");
        }
    }

    @Override
    @Transactional
    public Result<Object> ingestBuiltinMarkdown(String title, String markdown) {
        if (!StringUtils.hasText(title)) return Result.error(400, "内置语料标题不能为空");
        if (!StringUtils.hasText(markdown)) return Result.error(400, "内置语料内容为空");
        return ingestText(title.trim(), 0L, markdown, true);
    }

    private Result<Object> ingestText(String title, Long sourceFileId, String text, boolean skipIfExists) {
        if (skipIfExists) {
            CorpusDocument exists = corpusDocumentMapper.selectOne(new LambdaQueryWrapper<CorpusDocument>()
                    .eq(CorpusDocument::getTitle, title)
                    .eq(CorpusDocument::getSourceFileId, sourceFileId)
                    .eq(CorpusDocument::getIsDeleted, 0)
                    .last("limit 1"));
            if (exists != null) {
                Map<String, Object> already = new HashMap<>();
                already.put("documentId", exists.getId());
                already.put("chunkCount", countChunks(exists.getId()));
                already.put("skipped", true);
                return Result.ok(already);
            }
        }
        CorpusDocument document = new CorpusDocument();
        document.setTitle(title);
        document.setSourceFileId(sourceFileId);
        document.setStatus("ready");
        document.setCreateTime(LocalDateTime.now());
        document.setUpdateTime(LocalDateTime.now());
        corpusDocumentMapper.insert(document);

        List<String> chunks = chunkingService.chunk(text);
        int idx = 0;
        for (String chunkText : chunks) {
            CorpusChunk chunk = new CorpusChunk();
            chunk.setDocumentId(document.getId());
            chunk.setChunkIndex(idx++);
            chunk.setChunkText(chunkText);
            chunk.setTextLength(chunkText.length());
            chunk.setTopicTags(title);
            chunk.setDifficultyHint("medium");
            chunk.setCreateTime(LocalDateTime.now());
            chunk.setUpdateTime(LocalDateTime.now());
            corpusChunkMapper.insert(chunk);
            milvusRetrievalService.indexChunk(chunk);
        }
        Map<String, Object> out = new HashMap<>();
        out.put("documentId", document.getId());
        out.put("chunkCount", chunks.size());
        out.put("skipped", false);
        return Result.ok(out);
    }

    private long countChunks(Long documentId) {
        return corpusChunkMapper.selectCount(new LambdaQueryWrapper<CorpusChunk>()
                .eq(CorpusChunk::getDocumentId, documentId)
                .eq(CorpusChunk::getIsDeleted, 0));
    }

    private String readText(InputStream is) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int len;
        while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
        return bos.toString(StandardCharsets.UTF_8);
    }
}
