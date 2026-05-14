package com.blog.service.assistant;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.blog.entity.assistant.AssistantMessage;
import com.blog.entity.assistant.AssistantSession;
import com.blog.mapper.assistant.AssistantMessageMapper;
import com.blog.mapper.assistant.AssistantSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AssistantSessionService {

    private final AssistantSessionMapper assistantSessionMapper;
    private final AssistantMessageMapper assistantMessageMapper;

    @Transactional(rollbackFor = Exception.class)
    public AssistantSession createSession(Long userId, String title) {
        AssistantSession s = new AssistantSession();
        s.setUserId(userId);
        s.setTitle(title == null || title.isBlank() ? "新对话" : title.trim().substring(0, Math.min(256, title.length())));
        s.setCreateTime(LocalDateTime.now());
        assistantSessionMapper.insert(s);
        return s;
    }

    public Page<AssistantSession> pageSessions(Long userId, long page, long size) {
        long p = page < 1 ? 1 : page;
        long sz = Math.min(Math.max(size, 1), 50);
        Page<AssistantSession> pager = new Page<>(p, sz);
        return assistantSessionMapper.selectPage(pager, new LambdaQueryWrapper<AssistantSession>()
                .eq(AssistantSession::getUserId, userId)
                .orderByDesc(AssistantSession::getCreateTime));
    }

    public AssistantSession ownedSession(Long userId, Long sessionId) {
        if (sessionId == null) {
            return null;
        }
        AssistantSession s = assistantSessionMapper.selectById(sessionId);
        if (s == null || !Objects.equals(s.getUserId(), userId)) {
            return null;
        }
        return s;
    }

    public List<AssistantMessage> listMessagesAsc(Long userId, Long sessionId) {
        if (ownedSession(userId, sessionId) == null) {
            return List.of();
        }
        return assistantMessageMapper.selectList(new LambdaQueryWrapper<AssistantMessage>()
                .eq(AssistantMessage::getSessionId, sessionId)
                .orderByAsc(AssistantMessage::getCreateTime)
                .last("LIMIT 80"));
    }

    @Transactional(rollbackFor = Exception.class)
    public void appendMessage(Long userId, Long sessionId, String role, String content) {
        if (ownedSession(userId, sessionId) == null) {
            throw new IllegalArgumentException("会话不存在");
        }
        AssistantMessage m = new AssistantMessage();
        m.setSessionId(sessionId);
        m.setRole(role);
        m.setContent(content == null ? "" : content);
        m.setCreateTime(LocalDateTime.now());
        assistantMessageMapper.insert(m);
    }

    @Transactional(rollbackFor = Exception.class)
    public void touchSessionTitleIfDefault(Long userId, Long sessionId, String firstQuestion) {
        AssistantSession s = ownedSession(userId, sessionId);
        if (s == null || firstQuestion == null || firstQuestion.isBlank()) {
            return;
        }
        String t = s.getTitle();
        if (t == null || t.isBlank() || "新对话".equals(t)) {
            String nt = firstQuestion.trim();
            if (nt.length() > 48) {
                nt = nt.substring(0, 48) + "…";
            }
            AssistantSession patch = new AssistantSession();
            patch.setId(sessionId);
            patch.setTitle(nt);
            assistantSessionMapper.updateById(patch);
        }
    }
}
