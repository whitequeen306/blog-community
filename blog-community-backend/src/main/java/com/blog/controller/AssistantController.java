package com.blog.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.blog.dto.PageResult;
import com.blog.dto.Result;
import com.blog.dto.assistant.AssistantQueryDTO;
import com.blog.entity.assistant.AssistantDocument;
import com.blog.entity.assistant.AssistantMessage;
import com.blog.entity.assistant.AssistantSession;
import com.blog.service.assistant.AssistantDocumentService;
import com.blog.service.assistant.AssistantRagChatService;
import com.blog.service.assistant.AssistantSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/assistant")
@RequiredArgsConstructor
public class AssistantController {

    private final AssistantDocumentService assistantDocumentService;
    private final AssistantRagChatService assistantRagChatService;
    private final AssistantSessionService assistantSessionService;

    /**
     * 上传用户 Markdown：MinIO → 按标题/段落分块 → MySQL；向量写入 Milvus（若启用），向量来自 DashScope。
     */
    @PostMapping("/documents")
    public Result<Object> upload(@RequestParam("file") MultipartFile file) {
        try {
            Long uid = StpUtil.getLoginIdAsLong();
            String fn = file.getOriginalFilename();
            long bytes = file.getSize();
            log.info("[assistant/rag] HTTP 收到上传 userId={} name={} sizeBytes={}", uid, fn, bytes);
            long t0 = System.nanoTime();
            AssistantDocument doc = assistantDocumentService.ingestUpload(uid, file);
            long wallMs = (System.nanoTime() - t0) / 1_000_000L;
            log.info("[assistant/rag] HTTP 上传处理结束 userId={} documentId={} status={} wallMs={}", uid, doc.getId(), doc.getStatus(), wallMs);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("documentId", doc.getId());
            data.put("status", doc.getStatus());
            data.put("fileId", doc.getFileId());
            return Result.ok(data);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return Result.error(400, ex.getMessage());
        } catch (Exception ex) {
            log.error("[assistant] upload failed", ex);
            return Result.error(500, "文档上传处理失败");
        }
    }

    @GetMapping("/documents")
    public Result<Object> listDocuments(
            @RequestParam(required = false, defaultValue = "1") Long page,
            @RequestParam(required = false, defaultValue = "10") Long size) {
        Long uid = StpUtil.getLoginIdAsLong();
        Page<AssistantDocument> rs = assistantDocumentService.pageMyDocuments(uid, page, size);
        List<Map<String, Object>> rows = rs.getRecords().stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("originName", d.getOriginName());
            m.put("mimeType", d.getMimeType());
            m.put("status", d.getStatus());
            m.put("fileId", d.getFileId());
            m.put("createTime", d.getCreateTime());
            return m;
        }).collect(Collectors.toList());
        return Result.ok(new PageResult<>(rs.getCurrent(), rs.getSize(), rs.getTotal(),
                rs.getCurrent() * rs.getSize() < rs.getTotal(), rows));
    }

    @DeleteMapping("/documents/{documentId}")
    public Result<Object> deleteDocument(@PathVariable Long documentId) {
        Long uid = StpUtil.getLoginIdAsLong();
        boolean ok = assistantDocumentService.deleteOwned(uid, documentId);
        if (!ok) {
            return Result.error(404, "文档不存在或无权删除");
        }
        return Result.ok(Map.of("deleted", true));
    }

    @PostMapping("/sessions")
    public Result<Object> createSession(@RequestBody(required = false) Map<String, String> body) {
        Long uid = StpUtil.getLoginIdAsLong();
        String title = body != null ? body.get("title") : null;
        AssistantSession s = assistantSessionService.createSession(uid, title);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", s.getId());
        data.put("title", s.getTitle());
        data.put("createTime", s.getCreateTime());
        return Result.ok(data);
    }

    @GetMapping("/sessions")
    public Result<Object> listSessions(
            @RequestParam(required = false, defaultValue = "1") Long page,
            @RequestParam(required = false, defaultValue = "20") Long size) {
        Long uid = StpUtil.getLoginIdAsLong();
        Page<AssistantSession> rs = assistantSessionService.pageSessions(uid, page, size);
        List<Map<String, Object>> rows = rs.getRecords().stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("title", s.getTitle());
            m.put("createTime", s.getCreateTime());
            return m;
        }).collect(Collectors.toList());
        return Result.ok(new PageResult<>(rs.getCurrent(), rs.getSize(), rs.getTotal(),
                rs.getCurrent() * rs.getSize() < rs.getTotal(), rows));
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public Result<Object> listSessionMessages(@PathVariable Long sessionId) {
        Long uid = StpUtil.getLoginIdAsLong();
        if (assistantSessionService.ownedSession(uid, sessionId) == null) {
            return Result.error(404, "会话不存在或无权访问");
        }
        List<AssistantMessage> list = assistantSessionService.listMessagesAsc(uid, sessionId);
        List<Map<String, Object>> rows = list.stream().map(m -> {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", m.getId());
            o.put("role", m.getRole());
            o.put("content", m.getContent());
            o.put("createTime", m.getCreateTime());
            return o;
        }).collect(Collectors.toList());
        return Result.ok(Map.of("list", rows));
    }

    /**
     * 多轮对话 + 工具检索（Milvus 粗召回 + 词面重排）；未传 sessionId 时自动新建会话。
     */
    @PostMapping("/query")
    public Result<Object> query(@RequestBody @Valid AssistantQueryDTO dto) {
        try {
            Long uid = StpUtil.getLoginIdAsLong();
            AssistantRagChatService.ChatResult cr = assistantRagChatService.chat(uid, dto.getSessionId(), dto.getQuestion());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("answer", cr.answer());
            data.put("sessionId", cr.sessionId());
            return Result.ok(data);
        } catch (IllegalArgumentException ex) {
            return Result.error(400, ex.getMessage());
        } catch (GraphRunnerException ex) {
            log.warn("[assistant] chat agent failed: {}", ex.getMessage());
            return Result.error(500, "助教暂时不可用，请稍后重试");
        }
    }
}
