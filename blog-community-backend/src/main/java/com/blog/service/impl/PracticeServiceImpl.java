package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.blog.constants.PracticeConstants;
import com.blog.dto.PageResult;
import com.blog.dto.Result;
import com.blog.dto.practice.PracticePaperGenerateDTO;
import com.blog.dto.vo.practice.PracticePaperDetailVO;
import com.blog.dto.vo.practice.PracticePaperVO;
import com.blog.dto.vo.practice.PracticeQuestionVO;
import com.blog.entity.practice.PracticePaper;
import com.blog.mapper.practice.PracticePaperMapper;
import com.blog.service.FileService;
import com.blog.service.PracticeService;
import com.blog.service.impl.practice.MilvusRetrievalService;
import com.blog.service.impl.practice.PracticeChunkHit;
import com.blog.service.impl.practice.PracticePaperRenderer;
import com.blog.service.impl.practice.PracticePromptBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@Slf4j
public class PracticeServiceImpl implements PracticeService {
    private final PracticePaperMapper practicePaperMapper;
    private final MilvusRetrievalService retrievalService;
    private final PracticePromptBuilder promptBuilder;
    private final PracticePaperRenderer paperRenderer;
    private final FileService fileService;
    private final ChatClient questionChatClient;

    public PracticeServiceImpl(
            PracticePaperMapper practicePaperMapper,
            MilvusRetrievalService retrievalService,
            PracticePromptBuilder promptBuilder,
            PracticePaperRenderer paperRenderer,
            FileService fileService,
            @Qualifier("practiceQuestionChatClient") ChatClient questionChatClient
    ) {
        this.practicePaperMapper = practicePaperMapper;
        this.retrievalService = retrievalService;
        this.promptBuilder = promptBuilder;
        this.paperRenderer = paperRenderer;
        this.fileService = fileService;
        this.questionChatClient = questionChatClient;
    }

    @Override
    @Transactional
    public Result<Object> generatePaper(PracticePaperGenerateDTO dto) {
        Long uid = StpUtil.getLoginIdAsLong();
        String topic = StrUtil.blankToDefault(dto.getTopic(), "").trim();
        if (StrUtil.isBlank(topic)) return Result.error(400, "请输入出题主题");
        String difficulty = normalizeDifficulty(dto.getDifficulty());
        if (!PracticeConstants.SUPPORTED_DIFFICULTIES.contains(difficulty)) return Result.error(400, "难度不支持");
        List<String> selectedTypes = normalizeTypes(dto.getQuestionTypes());
        if (selectedTypes.isEmpty()) return Result.error(400, "请至少选择一种题型");
        int questionCount = dto.getQuestionCount() == null ? 10 : dto.getQuestionCount();
        if (questionCount < 1 || questionCount > 50) return Result.error(400, "题目数量需在1-50之间");
        boolean includeAnswers = Boolean.TRUE.equals(dto.getIncludeAnswers());

        PracticePaper paper = new PracticePaper();
        paper.setUserId(uid);
        paper.setTopic(StrUtil.sub(topic, 0, 200));
        paper.setDifficulty(difficulty);
        paper.setQuestionCount(questionCount);
        paper.setQuestionTypes(JSONUtil.toJsonStr(selectedTypes));
        paper.setStatus(PracticeConstants.PAPER_STATUS_GENERATING);
        paper.setCreateTime(LocalDateTime.now());
        paper.setUpdateTime(LocalDateTime.now());
        practicePaperMapper.insert(paper);

        try {
            List<PracticeChunkHit> context = retrievalService.search(topic, difficulty, 12);
            String prompt = promptBuilder.build(topic, difficulty, questionCount, selectedTypes, context, includeAnswers);
            List<PracticeQuestionVO> questions = generateAndValidateQuestions(prompt, questionCount, selectedTypes, includeAnswers);
            byte[] md = paperRenderer.renderMarkdown(topic, difficulty, questions, includeAnswers);
            String fileName = "practice-paper-" + paper.getId() + ".md";
            Long fileId = fileService.uploadBytes(md, fileName, "text/markdown", uid, "practice-paper").getId();

            paper.setPaperContent(JSONUtil.toJsonStr(questions));
            paper.setFileId(fileId);
            paper.setStatus(PracticeConstants.PAPER_STATUS_SUCCESS);
            paper.setErrorMessage(null);
            paper.setUpdateTime(LocalDateTime.now());
            practicePaperMapper.updateById(paper);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("paperId", paper.getId());
            data.put("fileId", fileId);
            data.put("status", paper.getStatus());
            data.put("includeAnswers", includeAnswers);
            data.put("questions", questions);
            return Result.ok(data);
        } catch (Exception e) {
            log.warn("generate practice paper failed, paperId={}, reason={}", paper.getId(), e.getMessage());
            paper.setStatus(PracticeConstants.PAPER_STATUS_FAILED);
            paper.setErrorMessage(StrUtil.sub(StrUtil.blankToDefault(e.getMessage(), "出题失败"), 0, 500));
            paper.setUpdateTime(LocalDateTime.now());
            practicePaperMapper.updateById(paper);
            return Result.error(500, "出题失败，请重试");
        }
    }

    @Override
    public Result<Object> listMyPapers(Long page, Long size) {
        Long uid = StpUtil.getLoginIdAsLong();
        long p = page == null || page < 1 ? 1 : page;
        long s = size == null ? 10 : Math.min(Math.max(size, 1), 50);
        Page<PracticePaper> pager = new Page<>(p, s);
        LambdaQueryWrapper<PracticePaper> qw = new LambdaQueryWrapper<PracticePaper>()
                .eq(PracticePaper::getUserId, uid)
                .orderByDesc(PracticePaper::getCreateTime);
        Page<PracticePaper> result = practicePaperMapper.selectPage(pager, qw);
        List<PracticePaperVO> list = result.getRecords().stream().map(this::toPaperVO).toList();
        return Result.ok(new PageResult<>(p, s, result.getTotal(), p * s < result.getTotal(), list));
    }

    @Override
    public Result<Object> detailMyPaper(Long paperId) {
        PracticePaper paper = findOwnPaper(paperId);
        if (paper == null) return Result.error(404, "试卷不存在");
        PracticePaperDetailVO vo = new PracticePaperDetailVO();
        vo.setId(paper.getId());
        vo.setTopic(paper.getTopic());
        vo.setDifficulty(paper.getDifficulty());
        vo.setQuestionCount(paper.getQuestionCount());
        vo.setQuestionTypes(parseTypeList(paper.getQuestionTypes()));
        vo.setStatus(paper.getStatus());
        vo.setFileId(paper.getFileId());
        vo.setErrorMessage(paper.getErrorMessage());
        vo.setCreateTime(paper.getCreateTime());
        vo.setQuestions(parseQuestionList(paper.getPaperContent()));
        return Result.ok(vo);
    }

    public PracticePaper findOwnPaper(Long paperId) {
        if (paperId == null) return null;
        Long uid = StpUtil.getLoginIdAsLong();
        PracticePaper paper = practicePaperMapper.selectById(paperId);
        if (paper == null || !Objects.equals(uid, paper.getUserId())) return null;
        return paper;
    }

    private List<PracticeQuestionVO> generateAndValidateQuestions(String prompt, int count, List<String> selectedTypes, boolean includeAnswers) {
        Map<String, Integer> typeTargets = buildTypeTargets(selectedTypes, count);
        String content = requestPaperJson(prompt);
        List<PracticeQuestionVO> parsed = parseQuestionPayload(content);
        rebalanceQuestionTypes(parsed, typeTargets);
        if (isValidQuestions(parsed, count, selectedTypes, includeAnswers)) return parsed;
        String retryContent = requestPaperJson(prompt + "\n再次提醒：输出合法JSON，题量严格等于要求。");
        List<PracticeQuestionVO> retried = parseQuestionPayload(retryContent);
        rebalanceQuestionTypes(retried, typeTargets);
        if (!isValidQuestions(retried, count, selectedTypes, includeAnswers)) {
            throw new IllegalStateException("模型输出格式不符合要求");
        }
        return retried;
    }

    private String requestPaperJson(String prompt) {
        return StrUtil.blankToDefault(questionChatClient.prompt().user(prompt).call().content(), "");
    }

    private boolean isValidQuestions(List<PracticeQuestionVO> questions, int count, List<String> selectedTypes, boolean includeAnswers) {
        if (questions == null || questions.size() != count) return false;
        for (PracticeQuestionVO q : questions) {
            if (q == null || !PracticeConstants.SUPPORTED_TYPES.contains(q.getType())) return false;
            if (!selectedTypes.contains(q.getType())) return false;
            if (StrUtil.isBlank(q.getStem())) return false;
            if (PracticeConstants.TYPE_CHOICE.equals(q.getType()) && (q.getOptions() == null || q.getOptions().size() != 4)) return false;
            if (PracticeConstants.TYPE_JUDGE.equals(q.getType()) && (q.getOptions() == null || q.getOptions().size() != 2)) return false;
            if (includeAnswers && StrUtil.isBlank(q.getAnswer())) return false;
            if (!includeAnswers && StrUtil.isNotBlank(q.getAnswer())) q.setAnswer(null);
        }
        return true;
    }

    private List<PracticeQuestionVO> parseQuestionPayload(String raw) {
        if (StrUtil.isBlank(raw)) return List.of();
        String json = extractJson(raw);
        if (StrUtil.isBlank(json)) return List.of();
        try {
            JSONObject root = JSONUtil.parseObj(json);
            JSONArray arr = root.getJSONArray("questions");
            if (arr == null) return List.of();
            List<PracticeQuestionVO> list = new ArrayList<>();
            for (Object item : arr) {
                JSONObject obj = JSONUtil.parseObj(item);
                PracticeQuestionVO q = new PracticeQuestionVO();
                q.setType(normalizeType(obj.getStr("type")));
                q.setStem(StrUtil.blankToDefault(obj.getStr("stem"), "").trim());
                JSONArray options = obj.getJSONArray("options");
                if (options != null) {
                    List<String> out = new ArrayList<>();
                    for (Object option : options) out.add(String.valueOf(option));
                    q.setOptions(out);
                }
                q.setAnswer(StrUtil.blankToDefault(obj.getStr("answer"), "").trim());
                if (q.getAnswer().isBlank()) {
                    q.setAnswer(null);
                }
                list.add(q);
            }
            int idx = 1;
            for (PracticeQuestionVO q : list) q.setNo(idx++);
            return list;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private void rebalanceQuestionTypes(List<PracticeQuestionVO> questions, Map<String, Integer> targets) {
        if (questions == null || questions.isEmpty() || targets == null || targets.isEmpty()) return;
        String fallback = targets.keySet().iterator().next();
        Map<String, Integer> current = new LinkedHashMap<>();
        for (String t : targets.keySet()) current.put(t, 0);
        for (PracticeQuestionVO q : questions) {
            if (!targets.containsKey(q.getType())) q.setType(fallback);
            current.put(q.getType(), current.getOrDefault(q.getType(), 0) + 1);
        }
        for (PracticeQuestionVO q : questions) {
            String t = q.getType();
            if (current.getOrDefault(t, 0) <= targets.getOrDefault(t, 0)) continue;
            String lacking = findLackingType(current, targets);
            if (lacking == null) continue;
            q.setType(lacking);
            current.put(t, current.get(t) - 1);
            current.put(lacking, current.getOrDefault(lacking, 0) + 1);
        }
    }

    private String findLackingType(Map<String, Integer> current, Map<String, Integer> targets) {
        for (String key : PracticeConstants.TYPE_PRIORITY) {
            if (current.getOrDefault(key, 0) < targets.getOrDefault(key, 0)) return key;
        }
        return null;
    }

    private Map<String, Integer> buildTypeTargets(List<String> types, int total) {
        if (types == null || types.isEmpty() || total <= 0) return Collections.emptyMap();
        int base = total / types.size();
        int remain = total % types.size();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < types.size(); i++) out.put(types.get(i), base + (i < remain ? 1 : 0));
        return out;
    }

    private String extractJson(String raw) {
        String text = raw.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) return text.substring(start, end + 1);
        return text;
    }

    private String normalizeDifficulty(String difficulty) {
        String d = StrUtil.blankToDefault(difficulty, "").trim().toLowerCase();
        if ("简单".equals(d)) return PracticeConstants.DIFFICULTY_EASY;
        if ("困难".equals(d)) return PracticeConstants.DIFFICULTY_HARD;
        if ("适中".equals(d)) return PracticeConstants.DIFFICULTY_MEDIUM;
        return d;
    }

    private String normalizeType(String type) {
        String t = StrUtil.blankToDefault(type, "").trim().toLowerCase();
        if ("选择题".equals(t)) return PracticeConstants.TYPE_CHOICE;
        if ("判断题".equals(t)) return PracticeConstants.TYPE_JUDGE;
        if ("简答题".equals(t)) return PracticeConstants.TYPE_SHORT;
        return t;
    }

    private List<String> normalizeTypes(List<String> types) {
        if (types == null || types.isEmpty()) return List.of();
        return new ArrayList<>(types.stream()
                .map(this::normalizeType)
                .filter(PracticeConstants.SUPPORTED_TYPES::contains)
                .distinct()
                .toList());
    }

    private PracticePaperVO toPaperVO(PracticePaper paper) {
        PracticePaperVO vo = new PracticePaperVO();
        vo.setId(paper.getId());
        vo.setTopic(paper.getTopic());
        vo.setDifficulty(paper.getDifficulty());
        vo.setQuestionCount(paper.getQuestionCount());
        vo.setQuestionTypes(parseTypeList(paper.getQuestionTypes()));
        vo.setStatus(paper.getStatus());
        vo.setFileId(paper.getFileId());
        vo.setCreateTime(paper.getCreateTime());
        return vo;
    }

    private List<String> parseTypeList(String json) {
        if (StrUtil.isBlank(json)) return List.of();
        try {
            JSONArray arr = JSONUtil.parseArray(json);
            return arr.stream().map(String::valueOf).collect(Collectors.toList());
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private List<PracticeQuestionVO> parseQuestionList(String json) {
        if (StrUtil.isBlank(json)) return List.of();
        try {
            JSONArray arr = JSONUtil.parseArray(json);
            List<PracticeQuestionVO> out = new ArrayList<>();
            int idx = 1;
            for (Object item : arr) {
                JSONObject obj = JSONUtil.parseObj(item);
                PracticeQuestionVO q = new PracticeQuestionVO();
                q.setNo(idx++);
                q.setType(obj.getStr("type"));
                q.setStem(obj.getStr("stem"));
                JSONArray options = obj.getJSONArray("options");
                if (options != null) q.setOptions(options.stream().map(String::valueOf).toList());
                q.setAnswer(obj.getStr("answer"));
                out.add(q);
            }
            return out;
        } catch (Exception ignored) {
            return List.of();
        }
    }
}
