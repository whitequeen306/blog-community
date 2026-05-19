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
import com.blog.dto.vo.practice.PracticeGradeResponseVO;
import com.blog.dto.vo.practice.PracticeGradeResultVO;
import com.blog.dto.vo.practice.PracticePaperDetailVO;
import com.blog.dto.vo.practice.PracticePaperVO;
import com.blog.dto.vo.practice.PracticeQuestionVO;
import com.blog.entity.practice.PracticeGradeRecord;
import com.blog.entity.practice.PracticePaper;
import com.blog.mapper.practice.PracticeGradeRecordMapper;
import com.blog.mapper.practice.PracticePaperMapper;
import com.blog.mq.MqMessageSender;
import com.blog.mq.dto.ExamGenerateMessage;
import com.blog.service.FileService;
import com.blog.service.PracticeService;
import com.blog.service.impl.practice.PracticeChoiceAnswer;
import com.blog.service.impl.practice.PracticePaperRenderer;
import com.blog.service.impl.practice.agents.PracticePaperAgentOrchestrator;
import com.blog.websocket.PracticePaperWebSocketNotifier;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
public class PracticeServiceImpl implements PracticeService {
    private final PracticePaperMapper practicePaperMapper;
    private final PracticeGradeRecordMapper practiceGradeRecordMapper;
    private final PracticePaperRenderer paperRenderer;
    private final FileService fileService;
    private final PracticePaperAgentOrchestrator paperAgentOrchestrator;
    private final MqMessageSender mqMessageSender;
    private final PracticePaperWebSocketNotifier webSocketNotifier;
    private final StringRedisTemplate stringRedisTemplate;

    private static final int PRACTICE_GENERATE_MAX_PER_HOUR = 8;

    public PracticeServiceImpl(
            PracticePaperMapper practicePaperMapper,
            PracticeGradeRecordMapper practiceGradeRecordMapper,
            PracticePaperRenderer paperRenderer,
            FileService fileService,
            PracticePaperAgentOrchestrator paperAgentOrchestrator,
            MqMessageSender mqMessageSender,
            PracticePaperWebSocketNotifier webSocketNotifier,
            StringRedisTemplate stringRedisTemplate
    ) {
        this.practicePaperMapper = practicePaperMapper;
        this.practiceGradeRecordMapper = practiceGradeRecordMapper;
        this.paperRenderer = paperRenderer;
        this.fileService = fileService;
        this.paperAgentOrchestrator = paperAgentOrchestrator;
        this.mqMessageSender = mqMessageSender;
        this.webSocketNotifier = webSocketNotifier;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    @Transactional
    public Result<Object> generatePaper(PracticePaperGenerateDTO dto) {
        Long uid = StpUtil.getLoginIdAsLong();
        if (!checkPracticeGenerateRate(uid)) {
            return Result.fail("出题过于频繁，请稍后再试（每小时最多 " + PRACTICE_GENERATE_MAX_PER_HOUR + " 次）");
        }
        String topic = StrUtil.blankToDefault(dto.getTopic(), "").trim();
        if (StrUtil.isBlank(topic)) return Result.error(400, "请输入出题主题");
        String difficulty = normalizeDifficulty(dto.getDifficulty());
        if (!PracticeConstants.SUPPORTED_DIFFICULTIES.contains(difficulty)) return Result.error(400, "难度不支持");
        List<String> selectedTypes = normalizeTypes(dto.getQuestionTypes());
        if (selectedTypes.isEmpty()) return Result.error(400, "请至少选择一种题型");
        int questionCount = dto.getQuestionCount() == null ? 10 : dto.getQuestionCount();
        if (questionCount < 1 || questionCount > 50) return Result.error(400, "题目数量需在1-50之间");
        boolean includeAnswers = Boolean.TRUE.equals(dto.getIncludeAnswers());

        final Map<String, Integer> typeTargets;
        try {
            typeTargets = resolveTypeTargets(selectedTypes, questionCount, dto.getTypeCounts());
        } catch (IllegalArgumentException ex) {
            return Result.error(400, ex.getMessage());
        }

        PracticePaper paper = new PracticePaper();
        paper.setUserId(uid);
        paper.setTopic(StrUtil.sub(topic, 0, 200));
        paper.setDifficulty(difficulty);
        paper.setQuestionCount(questionCount);
        paper.setQuestionTypes(JSONUtil.toJsonStr(selectedTypes));
        paper.setStatus(PracticeConstants.PAPER_STATUS_GENERATING);
        paper.setIncludeAnswers(includeAnswers);
        paper.setCreateTime(LocalDateTime.now());
        paper.setUpdateTime(LocalDateTime.now());
        practicePaperMapper.insert(paper);

        String typeCountsJson = null;
        if (dto.getTypeCounts() != null && !dto.getTypeCounts().isEmpty()) {
            typeCountsJson = JSONUtil.toJsonStr(dto.getTypeCounts());
        }
        final Long paperId = paper.getId();
        final String mqTypeCountsJson = typeCountsJson;
        final ExamGenerateMessage examMessage = new ExamGenerateMessage(paperId, uid, mqTypeCountsJson);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    mqMessageSender.sendExamGenerate(examMessage);
                }
            });
        } else {
            log.warn("出卷事务同步未激活，立即发送 MQ, paperId={}", paperId);
            mqMessageSender.sendExamGenerate(examMessage);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paperId", paper.getId());
        data.put("status", PracticeConstants.PAPER_STATUS_QUEUED);
        data.put("statusLabel", PracticeConstants.paperStatusLabel(PracticeConstants.PAPER_STATUS_QUEUED));
        data.put("includeAnswers", includeAnswers);
        data.put("message", PracticeConstants.PAPER_QUEUE_MESSAGE);
        return Result.ok(data);
    }

    @Override
    public boolean processPaperGeneration(ExamGenerateMessage message) {
        Long paperId = message.getPaperId();
        PracticePaper paper = practicePaperMapper.selectById(paperId);
        if (paper == null) {
            log.warn("AI 出卷跳过：试卷不存在, paperId={}", paperId);
            return false;
        }
        if (!PracticeConstants.PAPER_STATUS_GENERATING.equals(paper.getStatus())) {
            log.info("AI 出卷跳过（队列积压或重复消息，库中已非 generating）, paperId={}, status={}",
                    paperId, paper.getStatus());
            return false;
        }
        Long uid = paper.getUserId();
        boolean includeAnswers = Boolean.TRUE.equals(paper.getIncludeAnswers());
        List<String> selectedTypes = parseTypeList(paper.getQuestionTypes());
        int questionCount = paper.getQuestionCount() == null ? 10 : paper.getQuestionCount();
        String topic = StrUtil.blankToDefault(paper.getTopic(), "");
        String difficulty = normalizeDifficulty(paper.getDifficulty());

        Map<String, Integer> typeTargets;
        try {
            typeTargets = resolveTypeTargetsFromJson(message.getTypeCountsJson(), selectedTypes, questionCount);
        } catch (IllegalArgumentException ex) {
            markPaperFailed(paper, ex.getMessage());
            webSocketNotifier.notifyPaperReady(uid, paperId, PracticeConstants.PAPER_STATUS_FAILED,
                    includeAnswers, ex.getMessage(), topic);
            return true;
        }

        try {
            List<PracticeQuestionVO> questions = generateAndValidateQuestions(
                    topic, difficulty, questionCount, selectedTypes, includeAnswers, typeTargets);
            byte[] md = paperRenderer.renderMarkdown(topic, difficulty, questions, includeAnswers);
            String fileName = "practice-paper-" + paper.getId() + ".md";
            Long fileId = fileService.uploadBytes(md, fileName, "text/markdown", uid, "practice-paper").getId();

            paper.setPaperContent(JSONUtil.toJsonStr(questions));
            paper.setFileId(fileId);
            paper.setStatus(PracticeConstants.PAPER_STATUS_SUCCESS);
            paper.setErrorMessage(null);
            paper.setUpdateTime(LocalDateTime.now());
            practicePaperMapper.updateById(paper);

            log.info("AI 出卷完成, paperId={}, userId={}", paperId, uid);
            webSocketNotifier.notifyPaperReady(uid, paperId, PracticeConstants.PAPER_WS_STATUS_COMPLETED,
                    includeAnswers, null, topic);
        } catch (Exception e) {
            log.warn("AI 出卷失败, paperId={}, reason={}", paperId, e.getMessage());
            markPaperFailed(paper, StrUtil.blankToDefault(e.getMessage(), "出题失败"));
            webSocketNotifier.notifyPaperReady(uid, paperId, PracticeConstants.PAPER_STATUS_FAILED,
                    includeAnswers, paper.getErrorMessage(), topic);
        }
        return true;
    }

    private void markPaperFailed(PracticePaper paper, String message) {
        paper.setStatus(PracticeConstants.PAPER_STATUS_FAILED);
        paper.setErrorMessage(StrUtil.sub(StrUtil.blankToDefault(message, "出题失败"), 0, 500));
        paper.setUpdateTime(LocalDateTime.now());
        practicePaperMapper.updateById(paper);
    }

    private boolean checkPracticeGenerateRate(Long userId) {
        if (userId == null) {
            return false;
        }
        String key = "practice:generate:rate:" + userId;
        Long n = stringRedisTemplate.opsForValue().increment(key);
        if (n != null && n == 1L) {
            stringRedisTemplate.expire(key, Duration.ofHours(1));
        }
        return n != null && n <= PRACTICE_GENERATE_MAX_PER_HOUR;
    }

    private Map<String, Integer> resolveTypeTargetsFromJson(
            String typeCountsJson, List<String> selectedTypes, int questionCount) {
        if (selectedTypes.size() <= 1 || StrUtil.isBlank(typeCountsJson)) {
            return buildTypeTargets(selectedTypes, questionCount);
        }
        Map<String, Integer> input = new LinkedHashMap<>();
        JSONObject obj = JSONUtil.parseObj(typeCountsJson);
        for (String key : obj.keySet()) {
            input.put(key, obj.getInt(key));
        }
        return resolveTypeTargets(selectedTypes, questionCount, input);
    }

    @Override
    public Result<Object> listMyPapers(Long page, Long size, Boolean includeAnswersFilter) {
        Long uid = StpUtil.getLoginIdAsLong();
        repairIncludeAnswersForUser(uid);
        long p = page == null || page < 1 ? 1 : page;
        long s = size == null ? 10 : Math.min(Math.max(size, 1), 50);
        Page<PracticePaper> pager = new Page<>(p, s);
        LambdaQueryWrapper<PracticePaper> qw = new LambdaQueryWrapper<PracticePaper>()
                .eq(PracticePaper::getUserId, uid)
                .orderByDesc(PracticePaper::getCreateTime);
        if (includeAnswersFilter != null) {
            qw.eq(PracticePaper::getIncludeAnswers, includeAnswersFilter);
        }
        Page<PracticePaper> result = practicePaperMapper.selectPage(pager, qw);
        List<Long> ids = result.getRecords().stream().map(PracticePaper::getId).toList();
        Set<Long> gradedIds = ids.isEmpty() ? Set.of() : fetchGradedPaperIds(uid, ids);
        List<PracticePaperVO> list = result.getRecords().stream()
                .map(row -> toPaperVO(row, gradedIds.contains(row.getId())))
                .toList();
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
        vo.setStatusLabel(PracticeConstants.paperStatusLabel(paper.getStatus()));
        vo.setFileId(paper.getFileId());
        vo.setErrorMessage(paper.getErrorMessage());
        vo.setCreateTime(paper.getCreateTime());
        List<PracticeQuestionVO> questions = parseQuestionList(paper.getPaperContent());
        boolean studyRef = resolveIncludeAnswers(paper);
        vo.setIncludeAnswers(studyRef);
        if (!studyRef) {
            PracticeGradeRecord rec = practiceGradeRecordMapper.selectOne(new LambdaQueryWrapper<PracticeGradeRecord>()
                    .eq(PracticeGradeRecord::getUserId, StpUtil.getLoginIdAsLong())
                    .eq(PracticeGradeRecord::getPaperId, paper.getId()));
            if (rec == null) {
                stripChoiceAnswersForClient(questions);
            }
            if (rec != null) {
                vo.setGraded(true);
                vo.setLastUserAnswers(parseUserAnswersMap(rec.getUserAnswersJson()));
                PracticeGradeResponseVO last = new PracticeGradeResponseVO();
                last.setMistakesPersisted(rec.getMistakesPersisted());
                last.setGrading(JSONUtil.toBean(rec.getGradingJson(), PracticeGradeResultVO.class));
                vo.setLastGrade(last);
            } else {
                vo.setGraded(false);
                vo.setLastUserAnswers(null);
                vo.setLastGrade(null);
            }
        } else {
            vo.setGraded(false);
            vo.setLastUserAnswers(null);
            vo.setLastGrade(null);
        }
        vo.setQuestions(questions);
        return Result.ok(vo);
    }

    @Override
    @Transactional
    public Result<Object> deleteMyPaper(Long paperId) {
        PracticePaper paper = findOwnPaper(paperId);
        if (paper == null) {
            return Result.error(404, "试卷不存在");
        }
        Long uid = StpUtil.getLoginIdAsLong();
        Long fid = paper.getFileId();
        if (fid != null) {
            fileService.deleteStoredFileForUploader(fid, uid);
        }
        practiceGradeRecordMapper.delete(new LambdaQueryWrapper<PracticeGradeRecord>()
                .eq(PracticeGradeRecord::getUserId, uid)
                .eq(PracticeGradeRecord::getPaperId, paperId));
        practicePaperMapper.deleteById(paperId);
        return Result.ok(Collections.singletonMap("deleted", true));
    }

    public PracticePaper findOwnPaper(Long paperId) {
        if (paperId == null) return null;
        Long uid = StpUtil.getLoginIdAsLong();
        PracticePaper paper = practicePaperMapper.selectById(paperId);
        if (paper == null || !Objects.equals(uid, paper.getUserId())) return null;
        return paper;
    }

    /** 闭卷未判卷：不向客户端透出选择题标答（卷面 JSON 仍保留供机判）。 */
    private void stripChoiceAnswersForClient(List<PracticeQuestionVO> questions) {
        if (questions == null) {
            return;
        }
        for (PracticeQuestionVO q : questions) {
            if (PracticeConstants.TYPE_CHOICE.equals(q.getType())) {
                q.setAnswer(null);
            }
        }
    }

    public enum PracticePaperAccess {
        NOT_FOUND,
        FORBIDDEN,
        OK
    }

    public record PracticePaperGate(PracticePaperAccess access, PracticePaper paper) {}

    /** 是否存在且属于当前登录用户（不校验生成状态）。 */
    public PracticePaperGate resolveOwnedPaper(Long paperId) {
        if (paperId == null) {
            return new PracticePaperGate(PracticePaperAccess.NOT_FOUND, null);
        }
        PracticePaper paper = practicePaperMapper.selectById(paperId);
        if (paper == null) {
            return new PracticePaperGate(PracticePaperAccess.NOT_FOUND, null);
        }
        Long uid = StpUtil.getLoginIdAsLong();
        if (!Objects.equals(uid, paper.getUserId())) {
            return new PracticePaperGate(PracticePaperAccess.FORBIDDEN, null);
        }
        return new PracticePaperGate(PracticePaperAccess.OK, paper);
    }

    /** 解析已落库的 paper_content（与详情接口题库结构一致）。 */
    public List<PracticeQuestionVO> parseStoredQuestions(String paperContent) {
        return parseQuestionList(paperContent);
    }

    @Override
    public List<PracticeQuestionVO> loadQuestionsForCurrentUserPaper(Long paperId) {
        PracticePaperGate gate = resolveOwnedPaper(paperId);
        if (gate.access() != PracticePaperAccess.OK || gate.paper() == null) {
            return Collections.emptyList();
        }
        return parseStoredQuestions(StrUtil.blankToDefault(gate.paper().getPaperContent(), "[]"));
    }

    private Map<String, Integer> resolveTypeTargets(List<String> selectedTypes, int questionCount, Map<String, Integer> input) {
        if (input != null && !input.isEmpty()) {
            LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
            for (String t : PracticeConstants.TYPE_PRIORITY) {
                if (!selectedTypes.contains(t)) continue;
                Integer raw = input.get(t);
                int v = raw == null ? 0 : raw;
                if (v < 0) {
                    throw new IllegalArgumentException("题型数量不能为负：" + t);
                }
                out.put(t, v);
            }
            for (String k : input.keySet()) {
                if (!PracticeConstants.SUPPORTED_TYPES.contains(k)) {
                    throw new IllegalArgumentException("未知题型：" + k);
                }
                if (!selectedTypes.contains(k)) {
                    throw new IllegalArgumentException("存在未选用的题型数量：" + k);
                }
            }
            int sum = out.values().stream().mapToInt(Integer::intValue).sum();
            if (sum != questionCount) {
                throw new IllegalArgumentException(
                        "各题型数量之和须等于总题数（当前合计 " + sum + "，总题数 " + questionCount + "）");
            }
            return out;
        }
        return buildTypeTargets(selectedTypes, questionCount);
    }

    private List<PracticeQuestionVO> generateAndValidateQuestions(
            String topic,
            String difficulty,
            int count,
            List<String> selectedTypes,
            boolean includeAnswers,
            Map<String, Integer> typeTargets) {
        String defaultType = resolveDefaultQuestionType(selectedTypes);
        String content = requestPaperViaAgents(topic, difficulty, includeAnswers, typeTargets);
        List<PracticeQuestionVO> parsed = parseQuestionPayload(content, defaultType);
        rebalanceQuestionTypes(parsed, typeTargets);
        trimExcessQuestions(parsed, count, typeTargets);
        String firstFail = describeQuestionValidationFailure(parsed, count, selectedTypes, includeAnswers, typeTargets);
        if (firstFail == null) {
            return parsed;
        }
        log.warn("[practice] 首次出题校验未通过，将重试 pipeline。原因: {}", firstFail);
        String retryContent = requestPaperViaAgents(topic, difficulty, includeAnswers, typeTargets);
        List<PracticeQuestionVO> retried = parseQuestionPayload(retryContent, defaultType);
        rebalanceQuestionTypes(retried, typeTargets);
        trimExcessQuestions(retried, count, typeTargets);
        String retryFail = describeQuestionValidationFailure(retried, count, selectedTypes, includeAnswers, typeTargets);
        if (retryFail != null) {
            log.warn("[practice] 重试后仍校验未通过: {}", retryFail);
            throw new IllegalStateException("模型输出格式不符合要求: " + retryFail);
        }
        return retried;
    }

    private String requestPaperViaAgents(
            String topic,
            String difficulty,
            boolean includeAnswers,
            Map<String, Integer> typeTargets
    ) {
        try {
            return StrUtil.blankToDefault(paperAgentOrchestrator.invokePipeline(typeTargets, topic, difficulty, includeAnswers), "");
        } catch (GraphRunnerException ex) {
            throw new IllegalStateException("AI 出题编排失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 模型终审常默认输出 10 题；在仅含单题型时 {@link #rebalanceQuestionTypes} 无法消化超量。
     * 从超出配额的题型中从后往前删题，直至总题数等于 count。
     */
    private static void trimExcessQuestions(List<PracticeQuestionVO> questions, int count, Map<String, Integer> typeTargets) {
        if (questions == null || questions.isEmpty() || typeTargets == null || typeTargets.isEmpty()) {
            return;
        }
        int guard = 0;
        while (questions.size() > count && guard++ < 256) {
            Map<String, Long> freq = questions.stream()
                    .collect(Collectors.groupingBy(PracticeQuestionVO::getType, Collectors.counting()));
            boolean removed = false;
            for (int i = questions.size() - 1; i >= 0; i--) {
                PracticeQuestionVO q = questions.get(i);
                if (q == null) {
                    questions.remove(i);
                    removed = true;
                    break;
                }
                String t = q.getType();
                long f = freq.getOrDefault(t, 0L);
                int tgt = typeTargets.getOrDefault(t, 0);
                if (f > tgt) {
                    questions.remove(i);
                    removed = true;
                    break;
                }
            }
            if (!removed) {
                questions.remove(questions.size() - 1);
            }
        }
    }

    /**
     * @return null 表示通过；否则为首个未通过项的简短说明（用于日志与 errorMessage）
     */
    private String describeQuestionValidationFailure(
            List<PracticeQuestionVO> questions,
            int count,
            List<String> selectedTypes,
            boolean includeAnswers,
            Map<String, Integer> typeTargets) {
        if (questions == null || questions.size() != count) {
            return "题数不符(期望" + count + ",实际" + (questions == null ? "null" : questions.size()) + ")";
        }
        int idx = 0;
        for (PracticeQuestionVO q : questions) {
            idx++;
            if (q == null || !PracticeConstants.SUPPORTED_TYPES.contains(q.getType())) {
                return "第" + idx + "题:type非法或空";
            }
            if (!selectedTypes.contains(q.getType())) {
                return "第" + idx + "题:type未在选用范围内";
            }
            if (StrUtil.isBlank(q.getStem())) {
                return "第" + idx + "题:题干为空";
            }
            if (PracticeConstants.TYPE_CHOICE.equals(q.getType())
                    && (q.getOptions() == null || q.getOptions().size() != 4)) {
                return "第" + idx + "题:选择题须4个选项";
            }
            if ((PracticeConstants.TYPE_SCENARIO.equals(q.getType()) || PracticeConstants.TYPE_SHORT.equals(q.getType()))
                    && q.getOptions() != null && !q.getOptions().isEmpty()) {
                return "第" + idx + "题:情景/简答不得含options";
            }
            if (includeAnswers && StrUtil.isBlank(q.getAnswer())) {
                return "第" + idx + "题:含答案模式下标答为空";
            }
            if (PracticeConstants.TYPE_CHOICE.equals(q.getType())) {
                if (StrUtil.isBlank(PracticeChoiceAnswer.extractLetter(q.getAnswer()))) {
                    return "第" + idx + "题:选择题无可解析字母标答";
                }
            }
            if (!includeAnswers && StrUtil.isNotBlank(q.getAnswer())
                    && !PracticeConstants.TYPE_CHOICE.equals(q.getType())) {
                q.setAnswer(null);
            }
        }
        if (typeTargets != null && !typeTargets.isEmpty()) {
            Map<String, Long> freq = questions.stream().collect(Collectors.groupingBy(PracticeQuestionVO::getType, Collectors.counting()));
            for (Map.Entry<String, Integer> e : typeTargets.entrySet()) {
                if (!Objects.equals(freq.getOrDefault(e.getKey(), 0L), Long.valueOf(e.getValue()))) {
                    return "题型计数不符(" + e.getKey() + "期望" + e.getValue() + ",实际" + freq.getOrDefault(e.getKey(), 0L) + ")";
                }
            }
        }
        return null;
    }

    private static String resolveDefaultQuestionType(List<String> selectedTypes) {
        if (selectedTypes == null || selectedTypes.isEmpty()) {
            return PracticeConstants.TYPE_SHORT;
        }
        return selectedTypes.get(0);
    }

    private List<PracticeQuestionVO> parseQuestionPayload(String raw, String defaultType) {
        if (StrUtil.isBlank(raw)) {
            return List.of();
        }
        String json = extractJson(raw);
        if (StrUtil.isBlank(json)) {
            log.warn("[practice] 模型输出中未提取到 JSON 对象");
            return List.of();
        }
        String fallbackType = StrUtil.blankToDefault(defaultType, PracticeConstants.TYPE_SHORT);
        try {
            JSONObject root = JSONUtil.parseObj(json);
            JSONArray arr = root.getJSONArray("questions");
            if (arr == null) {
                log.warn("[practice] JSON 缺少 questions 数组");
                return List.of();
            }
            List<PracticeQuestionVO> list = new ArrayList<>();
            for (Object item : arr) {
                PracticeQuestionVO q = questionFromJsonItem(item, fallbackType);
                if (q != null && StrUtil.isNotBlank(q.getStem())) {
                    list.add(q);
                }
            }
            int idx = 1;
            for (PracticeQuestionVO q : list) {
                q.setNo(idx++);
            }
            if (list.isEmpty() && !arr.isEmpty()) {
                log.warn("[practice] questions 有 {} 项但均未解析为合法题目（可能为裸字符串数组且 stem 为空）", arr.size());
            }
            return list;
        } catch (Exception e) {
            log.warn("[practice] 解析题目 JSON 失败: {}", e.getMessage());
            return List.of();
        }
    }

    /**
     * 兼容模型误输出 questions: ["题干1", ...]；优先按对象解析，失败时把字符串当作 stem。
     */
    private PracticeQuestionVO questionFromJsonItem(Object item, String defaultType) {
        if (item == null) {
            return null;
        }
        PracticeQuestionVO q = new PracticeQuestionVO();
        if (item instanceof CharSequence) {
            q.setType(defaultType);
            q.setStem(item.toString().trim());
            return q;
        }
        if (item instanceof JSONObject obj) {
            applyCommonQuestionFieldsFromJson(obj, q);
            if (StrUtil.isBlank(q.getType())) {
                q.setType(defaultType);
            }
            return q;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(item);
            applyCommonQuestionFieldsFromJson(obj, q);
            if (StrUtil.isBlank(q.getType())) {
                q.setType(defaultType);
            }
            return q;
        } catch (Exception e) {
            String asText = String.valueOf(item).trim();
            if (StrUtil.isBlank(asText)) {
                return null;
            }
            q.setType(defaultType);
            q.setStem(asText);
            return q;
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

    private static List<String> optionsFromQuestionJson(JSONArray options) {
        if (options == null) {
            return null;
        }
        List<String> out = new ArrayList<>(options.size());
        for (Object option : options) {
            out.add(String.valueOf(option));
        }
        return out;
    }

    /**
     * 模型有时用顶级字段 A/B/C/D 代替 options 数组；转为与题库一致的四项字符串列表。
     */
    private static List<String> choiceOptionsFromLetterKeys(JSONObject obj) {
        List<String> out = new ArrayList<>(4);
        for (String k : List.of("A", "B", "C", "D")) {
            String raw = StrUtil.blankToDefault(obj.getStr(k), "").trim();
            if (raw.isEmpty()) {
                return null;
            }
            if (StrUtil.startWithIgnoreCase(raw, k + ".") || StrUtil.startWithIgnoreCase(raw, k + "．")) {
                out.add(Character.toUpperCase(raw.charAt(0)) + raw.substring(1));
            } else {
                out.add(k + ". " + raw);
            }
        }
        return out;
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
        if ("场景题".equals(t) || "情景题".equals(t)) return PracticeConstants.TYPE_SCENARIO;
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

    private Set<Long> fetchGradedPaperIds(Long userId, List<Long> paperIds) {
        if (paperIds == null || paperIds.isEmpty()) {
            return Set.of();
        }
        List<PracticeGradeRecord> rows = practiceGradeRecordMapper.selectList(new LambdaQueryWrapper<PracticeGradeRecord>()
                .eq(PracticeGradeRecord::getUserId, userId)
                .in(PracticeGradeRecord::getPaperId, paperIds));
        return rows.stream().map(PracticeGradeRecord::getPaperId).collect(Collectors.toSet());
    }

    private Map<String, Object> parseUserAnswersMap(String json) {
        if (StrUtil.isBlank(json)) {
            return new HashMap<>();
        }
        try {
            JSONObject jo = JSONUtil.parseObj(json);
            Map<String, Object> out = new HashMap<>(jo.size());
            for (String key : jo.keySet()) {
                out.put(key, jo.get(key));
            }
            return out;
        } catch (Exception ignored) {
            return new HashMap<>();
        }
    }

    /** 卷面含参考答案：按「知识点/研读」使用，不参与闭卷作答与判卷。 */
    public boolean isStudyReferenceSheet(PracticePaper paper) {
        return resolveIncludeAnswers(paper);
    }

    private boolean resolveIncludeAnswers(PracticePaper paper) {
        Boolean col = paper.getIncludeAnswers();
        if (col != null) {
            return Boolean.TRUE.equals(col);
        }
        return paperContentHasOpenQuestionAnswer(StrUtil.blankToDefault(paper.getPaperContent(), ""));
    }

    /**
     * 旧数据无 {@code include_answers} 列时：若情景/简答题带标答则视为研读卷，否则闭卷（闭卷可含选择题机判标答）。
     */
    private boolean paperContentHasOpenQuestionAnswer(String paperContent) {
        for (PracticeQuestionVO q : parseQuestionList(paperContent)) {
            if (StrUtil.isBlank(q.getAnswer())) {
                continue;
            }
            String t = normalizeType(q.getType());
            if (PracticeConstants.TYPE_SCENARIO.equals(t) || PracticeConstants.TYPE_SHORT.equals(t)) {
                return true;
            }
        }
        return false;
    }

    private static final int REPAIR_INCLUDE_ANSWERS_BATCH = 200;

    private void repairIncludeAnswersForUser(Long userId) {
        List<PracticePaper> pending = practicePaperMapper.selectList(new LambdaQueryWrapper<PracticePaper>()
                .eq(PracticePaper::getUserId, userId)
                .isNull(PracticePaper::getIncludeAnswers)
                .last("LIMIT " + REPAIR_INCLUDE_ANSWERS_BATCH));
        if (pending.isEmpty()) {
            return;
        }
        for (PracticePaper row : pending) {
            boolean study = paperContentHasOpenQuestionAnswer(StrUtil.blankToDefault(row.getPaperContent(), ""));
            PracticePaper patch = new PracticePaper();
            patch.setId(row.getId());
            patch.setIncludeAnswers(study);
            practicePaperMapper.updateById(patch);
            row.setIncludeAnswers(study);
        }
    }

    private PracticePaperVO toPaperVO(PracticePaper paper, boolean graded) {
        PracticePaperVO vo = new PracticePaperVO();
        vo.setId(paper.getId());
        vo.setTopic(paper.getTopic());
        vo.setDifficulty(paper.getDifficulty());
        vo.setQuestionCount(paper.getQuestionCount());
        vo.setQuestionTypes(parseTypeList(paper.getQuestionTypes()));
        vo.setStatus(paper.getStatus());
        vo.setStatusLabel(PracticeConstants.paperStatusLabel(paper.getStatus()));
        vo.setFileId(paper.getFileId());
        vo.setCreateTime(paper.getCreateTime());
        vo.setIncludeAnswers(resolveIncludeAnswers(paper));
        vo.setGraded(graded && !resolveIncludeAnswers(paper));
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
                applyCommonQuestionFieldsFromJson(obj, q);
                out.add(q);
            }
            return out;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    /**
     * 从出题 JSON 填充题型、题干、选项、标答；与 {@link #parseQuestionPayload} 逻辑一致，供落库后再解析（判卷、错题本）使用。
     */
    private void applyCommonQuestionFieldsFromJson(JSONObject obj, PracticeQuestionVO q) {
        String normalizedType = normalizeType(obj.getStr("type"));
        q.setType(normalizedType);
        String stem = StrUtil.blankToDefault(obj.getStr("stem"), "").trim();
        if (StrUtil.isBlank(stem)) {
            stem = StrUtil.blankToDefault(obj.getStr("question"), "").trim();
        }
        q.setStem(stem);
        List<String> optionList = optionsFromQuestionJson(obj.getJSONArray("options"));
        if (PracticeConstants.TYPE_CHOICE.equals(normalizedType)
                && (optionList == null || optionList.size() != 4)) {
            List<String> fromLetters = choiceOptionsFromLetterKeys(obj);
            if (fromLetters != null) {
                optionList = fromLetters;
            }
        }
        if (optionList != null && !optionList.isEmpty()) {
            q.setOptions(optionList);
        }
        String ans = resolveChoiceAnswerRaw(obj).trim();
        q.setAnswer(ans.isEmpty() ? null : ans);
    }

    /** 合并多种常见键上的选择题标答（含 0–3 或 1–4 数字下标）。 */
    private static String resolveChoiceAnswerRaw(JSONObject obj) {
        if (obj == null) {
            return "";
        }
        Object ansObj = obj.get("answer");
        if (ansObj instanceof Number num) {
            int idx = num.intValue();
            if (idx >= 0 && idx <= 3) {
                return String.valueOf((char) ('A' + idx));
            }
            if (idx >= 1 && idx <= 4) {
                return String.valueOf((char) ('A' + (idx - 1)));
            }
        }
        String a = StrUtil.blankToDefault(obj.getStr("answer"), "").trim();
        if (!a.isEmpty()) {
            return a;
        }
        a = StrUtil.blankToDefault(obj.getStr("correctAnswer"), "").trim();
        if (!a.isEmpty()) {
            return a;
        }
        a = StrUtil.blankToDefault(obj.getStr("correct"), "").trim();
        if (!a.isEmpty()) {
            return a;
        }
        Object n = obj.get("correctIndex");
        if (n instanceof Number num2) {
            int idx = num2.intValue();
            if (idx >= 0 && idx <= 3) {
                return String.valueOf((char) ('A' + idx));
            }
            if (idx >= 1 && idx <= 4) {
                return String.valueOf((char) ('A' + (idx - 1)));
            }
        }
        return "";
    }
}
