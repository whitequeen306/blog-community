package com.blog.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.blog.constants.PracticeConstants;
import com.blog.dto.Result;
import com.blog.dto.practice.PracticePaperGradeDTO;
import com.blog.dto.vo.practice.PracticeGradeDetailVO;
import com.blog.dto.vo.practice.PracticeGradeResponseVO;
import com.blog.dto.vo.practice.PracticeGradeResultVO;
import com.blog.dto.vo.practice.PracticeQuestionVO;
import com.blog.entity.practice.PracticeGradeRecord;
import com.blog.entity.practice.PracticePaper;
import com.blog.mapper.practice.PracticeGradeRecordMapper;
import com.blog.service.PracticeGradingService;
import com.blog.service.PracticeMistakeBookService;
import com.blog.service.impl.practice.agents.PracticeGradeReactAgentRunner;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class PracticeGradingServiceImpl implements PracticeGradingService {

    private static final Pattern LETTER_CHOICE = Pattern.compile("\\b([ABCD])\\b", Pattern.CASE_INSENSITIVE);

    private final PracticeServiceImpl practiceServiceImpl;
    private final PracticeGradeReactAgentRunner gradeReactAgentRunner;
    private final PracticeMistakeBookService practiceMistakeBookService;
    private final PracticeGradeRecordMapper practiceGradeRecordMapper;

    public PracticeGradingServiceImpl(
            PracticeServiceImpl practiceServiceImpl,
            PracticeGradeReactAgentRunner gradeReactAgentRunner,
            PracticeMistakeBookService practiceMistakeBookService,
            PracticeGradeRecordMapper practiceGradeRecordMapper
    ) {
        this.practiceServiceImpl = practiceServiceImpl;
        this.gradeReactAgentRunner = gradeReactAgentRunner;
        this.practiceMistakeBookService = practiceMistakeBookService;
        this.practiceGradeRecordMapper = practiceGradeRecordMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Object> gradePaper(PracticePaperGradeDTO dto) {
        Map<String, Object> userAnswersRaw = dto.getUserAnswers();
        if (userAnswersRaw == null || userAnswersRaw.isEmpty()) {
            return Result.error(400, "请至少提交一题的作答");
        }

        PracticeServiceImpl.PracticePaperGate gate = practiceServiceImpl.resolveOwnedPaper(dto.getPaperId());
        if (gate.access() == PracticeServiceImpl.PracticePaperAccess.NOT_FOUND) {
            return Result.error(404, "试卷不存在");
        }
        if (gate.access() == PracticeServiceImpl.PracticePaperAccess.FORBIDDEN) {
            return Result.error(403, "无权判阅该试卷");
        }
        PracticePaper paper = gate.paper();
        Long uid = StpUtil.getLoginIdAsLong();
        if (!PracticeConstants.PAPER_STATUS_SUCCESS.equals(paper.getStatus())) {
            return Result.error(400, "试卷未完成生成或已失败，无法判卷");
        }
        if (practiceServiceImpl.isStudyReferenceSheet(paper)) {
            return Result.error(400, "该卷为「题目+参考答案」研读模式，不提供闭卷作答与判卷");
        }

        if (practiceGradeRecordMapper.selectCount(new LambdaQueryWrapper<PracticeGradeRecord>()
                .eq(PracticeGradeRecord::getUserId, uid)
                .eq(PracticeGradeRecord::getPaperId, dto.getPaperId())) > 0) {
            return Result.error(400, "该试卷已判过卷，请在预览中查看历史作答与成绩");
        }

        List<PracticeQuestionVO> questions = practiceServiceImpl.parseStoredQuestions(paper.getPaperContent());
        if (questions == null || questions.isEmpty()) {
            return Result.error(400, "试卷题目数据为空");
        }

        List<PracticeQuestionVO> openQuestions = questions.stream().filter(q -> !isChoiceQuestion(q)).toList();

        JSONObject agentPayload = new JSONObject(true);
        JSONArray openArr = new JSONArray();
        for (PracticeQuestionVO q : openQuestions) {
            int no = resolveQuestionNo(questions.indexOf(q), q);
            JSONObject o = new JSONObject(true);
            o.set("questionIndex", no);
            o.set("type", normalizeType(normalizeQuestionTypeForVo(StrUtil.blankToDefault(q.getType(), ""))));
            o.set("stem", StrUtil.blankToDefault(q.getStem(), ""));
            o.set("referenceAnswer", StrUtil.blankToDefault(q.getAnswer(), ""));
            openArr.add(o);
        }
        agentPayload.set("openQuestions", openArr);

        JSONObject userAnswersForAgent = new JSONObject(true);
        for (PracticeQuestionVO q : openQuestions) {
            String key = String.valueOf(resolveQuestionNo(questions.indexOf(q), q));
            if (userAnswersRaw.containsKey(key)) {
                userAnswersForAgent.set(key, userAnswersRaw.get(key));
            }
        }
        agentPayload.set("userAnswers", userAnswersForAgent);

        int choiceCorrect = 0;
        int choiceTotal = 0;
        LinkedHashMap<Integer, PracticeGradeDetailVO> choiceDetails = new LinkedHashMap<>();
        for (int i = 0; i < questions.size(); i++) {
            PracticeQuestionVO q = questions.get(i);
            if (!isChoiceQuestion(q)) {
                continue;
            }
            int no = resolveQuestionNo(i, q);
            choiceTotal++;
            PracticeGradeDetailVO row = gradeChoiceDetail(q, userAnswersRaw.get(String.valueOf(no)), no);
            choiceDetails.put(no, row);
            if (Objects.equals(row.getScore(), row.getMaxScore())) {
                choiceCorrect++;
            }
        }
        agentPayload.set("choiceOutcome", String.format(
                Locale.CHINA,
                "选择题已由 Java 机判并入总分：本题卷共 %d 道选择题，答对 %d 道（每题满分 %d 分）。",
                choiceTotal,
                choiceCorrect,
                PracticeConstants.CHOICE_QUESTION_MAX_SCORE
        ));

        log.info("[practice/grade] start paperId={} uid={} questionCount={} openForAgent={}",
                dto.getPaperId(), uid, questions.size(), openQuestions.size());

        String summaryFromModel;
        Map<Integer, PracticeGradeDetailVO> openDetailByNo = new LinkedHashMap<>();

        try {
            if (!openQuestions.isEmpty()) {
                String rawModelText;
                try {
                    rawModelText = gradeReactAgentRunner.runGrading(JSONUtil.toJsonStr(agentPayload));
                } catch (GraphRunnerException ex) {
                    log.warn("[practice/grade] agent failed paperId={} reason={}", dto.getPaperId(), ex.getMessage());
                    return Result.error(500, "判卷服务暂时不可用，请稍后重试");
                }
                if (StrUtil.isBlank(rawModelText)) {
                    return Result.error(500, "模型未返回判卷结果");
                }
                JSONObject parsed = JSONUtil.parseObj(extractJson(rawModelText));
                openDetailByNo.putAll(parseOpenQuestionGrading(parsed.toString(), openQuestions, questions));
                summaryFromModel = StrUtil.blankToDefault(parsed.getStr("summary"), "").trim();
            } else {
                summaryFromModel = "本卷均为选择题，得分由系统根据选项比对得出。";
            }
        } catch (IllegalArgumentException ex) {
            log.warn("[practice/grade] parse validate failed paperId={} msg={}", dto.getPaperId(), ex.getMessage());
            return Result.error(500, "判卷结果解析失败，请重试");
        }

        PracticeGradeResultVO grading = mergeGrading(questions, choiceDetails, openDetailByNo, summaryFromModel);

        int mistakeCount = practiceMistakeBookService.persistWrongAnswers(uid, paper.getId(), grading, questions);

        PracticeGradeRecord row = new PracticeGradeRecord();
        row.setUserId(uid);
        row.setPaperId(paper.getId());
        row.setUserAnswersJson(JSONUtil.toJsonStr(userAnswersRaw));
        row.setGradingJson(JSONUtil.toJsonStr(grading));
        row.setMistakesPersisted(mistakeCount);
        row.setGradedAt(LocalDateTime.now());
        practiceGradeRecordMapper.insert(row);

        log.info("[practice/grade] end paperId={} uid={} total={}/{} mistakesPersisted={}",
                dto.getPaperId(),
                uid,
                grading.getTotalScore(),
                grading.getMaxScore(),
                mistakeCount
        );

        PracticeGradeResponseVO body = new PracticeGradeResponseVO();
        body.setGrading(grading);
        body.setMistakesPersisted(mistakeCount);
        return Result.ok(body);
    }

    private static PracticeGradeResultVO mergeGrading(
            List<PracticeQuestionVO> questions,
            LinkedHashMap<Integer, PracticeGradeDetailVO> choiceByNo,
            Map<Integer, PracticeGradeDetailVO> openByNo,
            String summary
    ) {
        List<PracticeGradeDetailVO> details = new ArrayList<>(questions.size());
        int sumScore = 0;
        int sumMax = 0;
        for (int i = 0; i < questions.size(); i++) {
            PracticeQuestionVO q = questions.get(i);
            int no = resolveQuestionNo(i, q);
            PracticeGradeDetailVO row;
            if (isChoiceQuestion(q)) {
                row = Objects.requireNonNull(choiceByNo.get(no));
            } else {
                row = Objects.requireNonNull(openByNo.get(no), "缺失开放题打分：" + no);
            }
            details.add(row);
            sumScore += row.getScore() == null ? 0 : row.getScore();
            sumMax += row.getMaxScore() == null ? 0 : row.getMaxScore();
        }
        PracticeGradeResultVO vo = new PracticeGradeResultVO();
        vo.setTotalScore(sumScore);
        vo.setMaxScore(sumMax);
        vo.setDetails(details);
        vo.setSummary(StrUtil.blankToDefault(summary, ""));
        return vo;
    }

    /** 题干顺序下标 {@code idx}（0-based）与 VO 对齐题号 */
    private static int resolveQuestionNo(int idx, PracticeQuestionVO q) {
        if (q.getNo() != null) {
            return q.getNo();
        }
        return idx + 1;
    }

    private static boolean isChoiceQuestion(PracticeQuestionVO q) {
        String t = normalizeQuestionTypeForVo(StrUtil.blankToDefault(q == null ? null : q.getType(), ""));
        return PracticeConstants.TYPE_CHOICE.equals(t);
    }

    private static String normalizeQuestionTypeForVo(String raw) {
        String t = StrUtil.blankToDefault(raw, "").trim().toLowerCase(Locale.ROOT);
        if ("选择题".equalsIgnoreCase(StrUtil.blankToDefault(raw, "").trim())) return PracticeConstants.TYPE_CHOICE;
        return switch (t) {
            case "选择题", "選擇題" -> PracticeConstants.TYPE_CHOICE;
            case "情景题", "情境题", "场景题", "場景題" -> PracticeConstants.TYPE_SCENARIO;
            case "简答题", "簡答题" -> PracticeConstants.TYPE_SHORT;
            default -> t;
        };
    }

    private static PracticeGradeDetailVO gradeChoiceDetail(PracticeQuestionVO q, Object userAnswerRaw, int expectedNo) {
        String correctLetter = extractChoiceLetter(q == null ? null : q.getAnswer());
        String userLetter = extractChoiceLetter(stringifyUserAnswer(userAnswerRaw));
        int max = PracticeConstants.CHOICE_QUESTION_MAX_SCORE;
        boolean ok = StrUtil.isNotBlank(correctLetter)
                && correctLetter.equalsIgnoreCase(userLetter);
        int score = ok ? max : 0;

        PracticeGradeDetailVO row = new PracticeGradeDetailVO();
        row.setQuestionIndex(expectedNo);
        row.setType(PracticeConstants.TYPE_CHOICE);
        String stem = "";
        if (q != null) {
            stem = StrUtil.blankToDefault(q.getStem(), "");
        }
        row.setQuestionText(stem);
        row.setUserAnswer(stringifyUserAnswer(userAnswerRaw));
        String ans = q != null ? q.getAnswer() : null;
        row.setCorrectAnswer(StrUtil.isNotBlank(correctLetter)
                ? correctLetter
                : (StrUtil.isBlank(ans) ? null : ans));
        row.setScore(score);
        row.setMaxScore(max);
        row.setFeedback("");
        return row;
    }

    /** 递归/结构化作答压成单行文本（选择题只取可读串参与字母抽取） */
    private static String stringifyUserAnswer(Object raw) {
        if (raw == null) {
            return "";
        }
        if (raw instanceof String s) {
            return s.trim();
        }
        if (raw instanceof Map<?, ?> m) {
            if (m.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!sb.isEmpty()) sb.append("; ");
                sb.append(stringifyUserAnswer(e.getValue()));
            }
            return sb.toString().trim();
        }
        if (raw instanceof JSONArray arr) {
            StringBuilder sb = new StringBuilder();
            for (Object o : arr) {
                if (!sb.isEmpty()) sb.append("; ");
                sb.append(stringifyUserAnswer(o));
            }
            return sb.toString().trim();
        }
        if (raw instanceof JSONObject jo) {
            StringBuilder sb = new StringBuilder();
            for (String key : jo.keySet()) {
                if (!sb.isEmpty()) sb.append("; ");
                sb.append(stringifyUserAnswer(jo.get(key)));
            }
            return sb.toString().trim();
        }
        return String.valueOf(raw).trim();
    }

    /** 从模型/卷面标答文本中抽取 A–D，供机判、错题展示等复用。 */
    public static String extractChoiceLetter(String raw) {
        if (StrUtil.isBlank(raw)) return "";
        String s = raw.trim().toUpperCase(Locale.ROOT);
        Matcher matcher = LETTER_CHOICE.matcher(s);
        if (matcher.find()) {
            return matcher.group(1).toUpperCase(Locale.ROOT);
        }
        String compact = s.replaceAll("\\s+", "");
        int i = compact.indexOf('（');
        if (i >= 0) {
            int j = compact.indexOf('）', i);
            if (j > i) {
                Matcher inner = LETTER_CHOICE.matcher(compact.substring(i, j));
                if (inner.find()) return inner.group(1).toUpperCase(Locale.ROOT);
            }
        }
        for (char c : new char[]{'A', 'B', 'C', 'D'}) {
            if (s.indexOf(c) >= 0) return String.valueOf(c);
        }
        return "";
    }

    /** 校验并解析模型对开放题的明细；返回 questionIndex -> row */
    private static Map<Integer, PracticeGradeDetailVO> parseOpenQuestionGrading(
            String json,
            List<PracticeQuestionVO> openQuestions,
            List<PracticeQuestionVO> allQuestions
    ) {
        JSONObject root = JSONUtil.parseObj(json);
        JSONArray detailsArr = root.getJSONArray("details");
        if (detailsArr == null || detailsArr.size() != openQuestions.size()) {
            throw new IllegalArgumentException("开放题 details 条目数须与 openQuestions 一致");
        }

        Set<Integer> expectedNos = new HashSet<>();
        for (PracticeQuestionVO q : openQuestions) {
            int idx = allQuestions.indexOf(q);
            expectedNos.add(resolveQuestionNo(idx, q));
        }

        LinkedHashMap<Integer, JSONObject> byQuestionIndex = new LinkedHashMap<>();
        for (int i = 0; i < detailsArr.size(); i++) {
            JSONObject d = JSONUtil.parseObj(detailsArr.get(i));
            Integer qIdx = parseIntStrict(d.get("questionIndex"), "details[" + i + "].questionIndex");
            if (!expectedNos.contains(qIdx)) {
                throw new IllegalArgumentException("details 含非开放题题号：" + qIdx);
            }
            if (byQuestionIndex.containsKey(qIdx)) {
                throw new IllegalArgumentException("details 中存在重复 questionIndex：" + qIdx);
            }
            byQuestionIndex.put(qIdx, d);
        }

        Map<Integer, PracticeGradeDetailVO> out = new LinkedHashMap<>();

        int sumScore = 0;
        int sumMax = 0;
        int modelTotalScore = parseIntStrict(root.get("totalScore"), "totalScore");
        int modelMaxScore = parseIntStrict(root.get("maxScore"), "maxScore");

        for (PracticeQuestionVO q : openQuestions) {
            int idx = allQuestions.indexOf(q);
            int expectedNo = resolveQuestionNo(idx, q);
            JSONObject d = byQuestionIndex.get(expectedNo);
            if (d == null) {
                throw new IllegalArgumentException("缺少开放题题号 " + expectedNo + " 的判卷明细");
            }
            String type = normalizeType(StrUtil.blankToDefault(d.getStr("type"), q.getType()));
            if (!(PracticeConstants.TYPE_SCENARIO.equals(type) || PracticeConstants.TYPE_SHORT.equals(type))) {
                throw new IllegalArgumentException("开放题明细题型非法：" + type);
            }
            String questionText = StrUtil.blankToDefault(d.getStr("questionText"),
                    StrUtil.blankToDefault(q.getStem(), ""));
            String userAnswer = StrUtil.blankToDefault(d.getStr("userAnswer"), "");
            String correctAnswer = StrUtil.blankToDefault(d.getStr("correctAnswer"),
                    StrUtil.blankToDefault(q.getAnswer(), ""));
            if ("null".equalsIgnoreCase(correctAnswer)) {
                correctAnswer = "";
            }

            Integer sc = parseIntNonNeg(d.get("score"), "score");
            Integer mx = parseIntNonNeg(d.get("maxScore"), "maxScore");
            if (sc > mx) {
                throw new IllegalArgumentException("单题得分不能大于满分");
            }

            PracticeGradeDetailVO row = new PracticeGradeDetailVO();
            row.setQuestionIndex(expectedNo);
            row.setType(type);
            row.setQuestionText(questionText);
            row.setUserAnswer(userAnswer);
            row.setCorrectAnswer(StrUtil.blankToDefault(correctAnswer, null));
            row.setScore(sc);
            row.setMaxScore(mx);
            row.setFeedback(StrUtil.blankToDefault(d.getStr("feedback"), "").trim());

            sumScore += sc;
            sumMax += mx;
            out.put(expectedNo, row);
        }

        if (!Objects.equals(sumScore, modelTotalScore)) {
            log.warn("[practice/grade] open totalScore mismatch model={} summed={}; using summed", modelTotalScore, sumScore);
        }
        if (!Objects.equals(sumMax, modelMaxScore)) {
            log.warn("[practice/grade] open maxScore mismatch model={} summed={}; using summed", modelMaxScore, sumMax);
        }
        return out;
    }

    private static String extractJson(String raw) {
        String text = raw.trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }

    private static String normalizeType(String t) {
        String x = StrUtil.blankToDefault(t, "").trim().toLowerCase(Locale.ROOT);
        return switch (x) {
            case "选择题", "選擇題" -> PracticeConstants.TYPE_CHOICE;
            case "情景题", "情境题", "场景题", "場景題" -> PracticeConstants.TYPE_SCENARIO;
            case "简答题", "簡答题" -> PracticeConstants.TYPE_SHORT;
            default -> x;
        };
    }

    private static int parseIntStrict(Object raw, String field) {
        if (raw == null) {
            throw new IllegalArgumentException("缺少字段 " + field);
        }
        BigDecimal bd = coerceNumber(raw, field);
        return bd.intValueExact();
    }

    private static int parseIntNonNeg(Object raw, String field) {
        int v = parseIntStrict(raw, field);
        if (v < 0) {
            throw new IllegalArgumentException(field + " 非法");
        }
        return v;
    }

    private static BigDecimal coerceNumber(Object raw, String field) {
        try {
            if (raw instanceof BigDecimal bd) {
                return bd.setScale(0, RoundingMode.HALF_UP);
            }
            return new BigDecimal(String.valueOf(raw).trim()).setScale(0, RoundingMode.HALF_UP);
        } catch (Exception ex) {
            throw new IllegalArgumentException("字段 " + field + " 非数值");
        }
    }
}
