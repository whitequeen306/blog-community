package com.blog.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.blog.constants.PracticeConstants;
import cn.hutool.json.JSONUtil;
import com.blog.dto.PageResult;
import com.blog.dto.Result;
import com.blog.dto.vo.practice.PracticeGradeDetailVO;
import com.blog.dto.vo.practice.PracticeGradeResultVO;
import com.blog.dto.vo.practice.PracticeMistakePaperAggRow;
import com.blog.dto.vo.practice.PracticeMistakePaperSummaryVO;
import com.blog.dto.vo.practice.PracticeMistakeVO;
import com.blog.dto.vo.practice.PracticeQuestionVO;
import com.blog.entity.practice.PracticeMistake;
import com.blog.entity.practice.PracticePaper;
import com.blog.mapper.practice.PracticeMistakeMapper;
import com.blog.mapper.practice.PracticePaperMapper;
import com.blog.service.FileService;
import com.blog.service.PracticeMistakeBookService;
import com.blog.service.PracticeService;
import com.blog.service.impl.practice.PracticeChoiceAnswer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
public class PracticeMistakeBookServiceImpl implements PracticeMistakeBookService {

    private final PracticeMistakeMapper practiceMistakeMapper;
    private final PracticePaperMapper practicePaperMapper;
    private final FileService fileService;
    private final PracticeService practiceService;

    public PracticeMistakeBookServiceImpl(
            PracticeMistakeMapper practiceMistakeMapper,
            PracticePaperMapper practicePaperMapper,
            FileService fileService,
            PracticeService practiceService) {
        this.practiceMistakeMapper = practiceMistakeMapper;
        this.practicePaperMapper = practicePaperMapper;
        this.fileService = fileService;
        this.practiceService = practiceService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int persistWrongAnswers(Long userId, Long paperId, PracticeGradeResultVO gradeResult, List<PracticeQuestionVO> questions) {
        if (gradeResult == null || gradeResult.getDetails() == null || gradeResult.getDetails().isEmpty()) {
            return 0;
        }
        int n = 0;
        Map<Integer, PracticeQuestionVO> voByNo = Map.of();
        if (questions != null && !questions.isEmpty()) {
            voByNo = questions.stream()
                    .filter(Objects::nonNull)
                    .filter(q -> q.getNo() != null)
                    .collect(Collectors.toMap(PracticeQuestionVO::getNo, q -> q, (a, b) -> a));
        }
        /*
         * 去重策略（同一用户·试卷·题号仅保留最新记录）：写入前先删除历史行，再插入新行。
         */
        for (PracticeGradeDetailVO d : gradeResult.getDetails()) {
            if (d == null || d.getQuestionIndex() == null || d.getScore() == null || d.getMaxScore() == null) {
                continue;
            }
            if (d.getScore() >= d.getMaxScore()) {
                continue;
            }
            practiceMistakeMapper.delete(new LambdaQueryWrapper<PracticeMistake>()
                    .eq(PracticeMistake::getUserId, userId)
                    .eq(PracticeMistake::getPaperId, paperId)
                    .eq(PracticeMistake::getQuestionNo, d.getQuestionIndex()));

            PracticeMistake row = new PracticeMistake();
            row.setUserId(userId);
            row.setPaperId(paperId);
            row.setQuestionNo(d.getQuestionIndex());
            row.setQuestionType(StrUtil.blankToDefault(d.getType(), "unknown"));
            row.setStem(StrUtil.blankToDefault(d.getQuestionText(), ""));
            PracticeQuestionVO qmeta = voByNo.get(d.getQuestionIndex());
            if (qmeta != null && qmeta.getOptions() != null && !qmeta.getOptions().isEmpty()) {
                row.setOptionsJson(JSONUtil.toJsonStr(qmeta.getOptions()));
            } else {
                row.setOptionsJson(null);
            }
            row.setUserAnswer(StrUtil.blankToDefault(d.getUserAnswer(), ""));
            row.setCorrectAnswer(StrUtil.isBlank(d.getCorrectAnswer()) ? null : d.getCorrectAnswer());
            row.setScore(d.getScore());
            row.setMaxScore(d.getMaxScore());
            row.setFeedback(StrUtil.blankToDefault(d.getFeedback(), ""));
            row.setCreateTime(LocalDateTime.now());
            practiceMistakeMapper.insert(row);
            n++;
        }
        return n;
    }

    @Override
    public Result<Object> pageMyMistakes(Long page, Long size, Long paperIdFilter) {
        Long uid = StpUtil.getLoginIdAsLong();
        long p = page == null || page < 1 ? 1 : page;
        long s = size == null ? 10 : Math.min(Math.max(size, 1), 50);
        Page<PracticeMistake> pager = new Page<>(p, s);
        LambdaQueryWrapper<PracticeMistake> qw = new LambdaQueryWrapper<PracticeMistake>()
                .eq(PracticeMistake::getUserId, uid)
                .eq(paperIdFilter != null, PracticeMistake::getPaperId, paperIdFilter)
                .orderByDesc(PracticeMistake::getCreateTime);
        Page<PracticeMistake> rs = practiceMistakeMapper.selectPage(pager, qw);
        List<PracticeMistakeVO> list = rs.getRecords().stream().map(this::toVo).collect(Collectors.toList());
        attachPaperTopics(uid, list);
        enrichMistakeOptionsFromPaper(list);
        return Result.ok(new PageResult<>(p, s, rs.getTotal(), p * s < rs.getTotal(), list));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Object> deleteMyMistake(Long mistakeId) {
        if (mistakeId == null) {
            return Result.error(400, "无效的错题编号");
        }
        Long uid = StpUtil.getLoginIdAsLong();
        PracticeMistake row = practiceMistakeMapper.selectById(mistakeId);
        if (row == null) {
            return Result.error(404, "记录不存在");
        }
        if (!Objects.equals(uid, row.getUserId())) {
            return Result.error(403, "无权删除该记录");
        }
        practiceMistakeMapper.deleteById(mistakeId);
        return Result.ok(Map.of("deleted", true));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Object> deleteMyMistakesBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Result.error(400, "请选择要删除的错题");
        }
        List<Long> cleaned = ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .limit(200)
                .toList();
        if (cleaned.isEmpty()) {
            return Result.error(400, "无效的错题编号");
        }
        Long uid = StpUtil.getLoginIdAsLong();
        int removed = practiceMistakeMapper.delete(new LambdaQueryWrapper<PracticeMistake>()
                .eq(PracticeMistake::getUserId, uid)
                .in(PracticeMistake::getId, cleaned));
        return Result.ok(Map.of("deleted", removed));
    }

    @Override
    public Result<Object> getMyMistakeDetail(Long mistakeId) {
        if (mistakeId == null || mistakeId <= 0) {
            return Result.error(400, "无效的错题编号");
        }
        Long uid = StpUtil.getLoginIdAsLong();
        PracticeMistake row = practiceMistakeMapper.selectById(mistakeId);
        if (row == null) {
            return Result.error(404, "记录不存在");
        }
        if (!Objects.equals(uid, row.getUserId())) {
            return Result.error(403, "无权查看该记录");
        }
        PracticeMistakeVO vo = toVo(row);
        List<PracticeMistakeVO> one = new ArrayList<>();
        one.add(vo);
        attachPaperTopics(uid, one);
        enrichMistakeOptionsFromPaper(one);
        return Result.ok(vo);
    }

    @Override
    public Result<Object> exportMyMistakesMarkdown(Long paperIdFilter) throws Exception {
        Long uid = StpUtil.getLoginIdAsLong();
        List<PracticeMistakeVO> rows = listMineForExport(paperIdFilter);
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        StringBuilder header = new StringBuilder();
        header.append("# 练习室错题本导出\n\n");
        header.append("- **用户 ID**：").append(uid).append("\n");
        header.append("- **生成时间**：").append(now).append("\n");
        header.append("- **导出范围**：");
        if (paperIdFilter != null) {
            header.append("已筛选试卷 paperId=").append(paperIdFilter);
        } else {
            header.append("全部错题");
        }
        header.append("\n\n---\n\n");
        String fileName = "practice-mistake-book-" + uid + "-" + System.currentTimeMillis() + ".md";
        return uploadMarkdownBytes(uid, fileName, header.toString() + renderMistakeRowsMarkdown(rows));
    }

    @Override
    public Result<Object> exportMyMistakesMarkdownByIds(List<Long> ids) throws Exception {
        if (ids == null || ids.isEmpty()) {
            return Result.error(400, "请选择要导出的错题");
        }
        LinkedHashSet<Long> ordered = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null && id > 0) {
                ordered.add(id);
                if (ordered.size() >= 200) {
                    break;
                }
            }
        }
        if (ordered.isEmpty()) {
            return Result.error(400, "无效的错题编号");
        }
        Long uid = StpUtil.getLoginIdAsLong();
        List<Long> idList = new ArrayList<>(ordered);
        List<PracticeMistakeVO> rows = listMineByIdsForExport(uid, idList);
        if (rows.isEmpty()) {
            return Result.error(400, "没有可导出的记录，所选错题可能已删除或无权访问");
        }
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        StringBuilder header = new StringBuilder();
        header.append("# 练习室错题本导出（勾选）\n\n");
        header.append("- **用户 ID**：").append(uid).append("\n");
        header.append("- **生成时间**：").append(now).append("\n");
        header.append("- **导出范围**：勾选导出，共 ").append(rows.size()).append(" 条（与请求 id 顺序一致；无效 id 已跳过）\n");
        header.append("\n---\n\n");
        String fileName = "practice-mistake-selected-" + uid + "-" + System.currentTimeMillis() + ".md";
        return uploadMarkdownBytes(uid, fileName, header.toString() + renderMistakeRowsMarkdown(rows));
    }

    @Override
    public Result<Object> listPapersWithMistakes() {
        Long uid = StpUtil.getLoginIdAsLong();
        List<PracticeMistakePaperAggRow> aggs = practiceMistakeMapper.aggregateMistakesByPaper(uid);
        if (aggs.isEmpty()) {
            return Result.ok(List.of());
        }
        Set<Long> paperIds = aggs.stream()
                .map(PracticeMistakePaperAggRow::getPaperId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<PracticePaper> papers = practicePaperMapper.selectList(new LambdaQueryWrapper<PracticePaper>()
                .eq(PracticePaper::getUserId, uid)
                .in(PracticePaper::getId, paperIds));
        Map<Long, String> topicById = papers.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(
                        PracticePaper::getId,
                        p -> StrUtil.blankToDefault(p.getTopic(), ""),
                        (a, b) -> a));
        List<PracticeMistakePaperSummaryVO> out = new ArrayList<>();
        for (PracticeMistakePaperAggRow a : aggs) {
            if (a.getPaperId() == null) {
                continue;
            }
            PracticeMistakePaperSummaryVO vo = new PracticeMistakePaperSummaryVO();
            vo.setPaperId(a.getPaperId());
            vo.setPaperTopic(topicById.getOrDefault(a.getPaperId(), ""));
            vo.setMistakeCount(a.getMistakeCount() == null ? 0 : a.getMistakeCount().intValue());
            vo.setLastMistakeTime(a.getLastMistakeTime());
            out.add(vo);
        }
        return Result.ok(out);
    }

    private Result<Object> uploadMarkdownBytes(Long uid, String fileName, String fullMd) throws Exception {
        byte[] bytes = fullMd.getBytes(StandardCharsets.UTF_8);
        Long fileId = fileService.uploadBytes(bytes, fileName, "text/markdown; charset=utf-8", uid, "practice-mistake-export").getId();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileId", fileId);
        data.put("fileName", fileName);
        data.put("downloadUrl", "/api/file/download/" + fileId);
        return Result.ok(data);
    }

    private String renderMistakeRowsMarkdown(List<PracticeMistakeVO> rows) {
        StringBuilder md = new StringBuilder();
        int seq = 1;
        for (PracticeMistakeVO r : rows) {
            md.append("## ").append(seq++).append(". （卷 ").append(r.getPaperId()).append(" 第 ").append(r.getQuestionNo()).append(" 题）\n\n");
            md.append("- **题型**：").append(r.getQuestionType()).append("\n\n");
            md.append("- **题目**：\n\n").append(quoteMultiline(StrUtil.blankToDefault(r.getStem(), ""))).append("\n\n");
            if (r.getOptions() != null && !r.getOptions().isEmpty()) {
                md.append("- **选项（含字母标签）**：\n\n");
                for (int i = 0; i < r.getOptions().size(); i++) {
                    String letter = String.valueOf((char) ('A' + i));
                    md.append("- **").append(letter).append("** ").append(quoteMultiline(StrUtil.blankToDefault(r.getOptions().get(i), ""))).append("\n");
                }
                md.append("\n");
            } else if (PracticeConstants.TYPE_CHOICE.equalsIgnoreCase(StrUtil.blankToDefault(r.getQuestionType(), "").trim())) {
                md.append("- **选项**：_（未在错题库中存档；若试卷仍在，请重新导出或重新判卷以写入选项）_\n\n");
            }
            md.append("- **用户答案**：\n\n").append(quoteMultiline(StrUtil.blankToDefault(r.getUserAnswer(), ""))).append("\n\n");
            md.append("- **标准答案**：\n\n").append(quoteMultiline(StrUtil.blankToDefault(r.getCorrectAnswer(), "（无）"))).append("\n\n");
            md.append("- **得分**：").append(r.getScore()).append(" / ").append(r.getMaxScore()).append("\n\n");
            md.append("- **评语**：").append(StrUtil.blankToDefault(r.getFeedback(), "（无）")).append("\n\n");
            md.append("\n---\n\n");
        }
        if (rows.isEmpty()) {
            md.append("_（暂无错题记录）_\n");
        }
        return md.toString();
    }

    private List<PracticeMistakeVO> listMineByIdsForExport(Long uid, List<Long> idsOrdered) {
        if (idsOrdered == null || idsOrdered.isEmpty()) {
            return List.of();
        }
        List<PracticeMistake> found = practiceMistakeMapper.selectList(new LambdaQueryWrapper<PracticeMistake>()
                .eq(PracticeMistake::getUserId, uid)
                .in(PracticeMistake::getId, idsOrdered));
        Map<Long, PracticeMistake> byId = found.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(PracticeMistake::getId, e -> e, (a, b) -> a));
        List<PracticeMistakeVO> out = new ArrayList<>();
        for (Long id : idsOrdered) {
            PracticeMistake e = byId.get(id);
            if (e != null) {
                out.add(toVo(e));
            }
        }
        attachPaperTopics(uid, out);
        enrichMistakeOptionsFromPaper(out);
        return out;
    }

    @Override
    public List<PracticeMistakeVO> listMineForExport(Long paperIdFilter) {
        Long uid = StpUtil.getLoginIdAsLong();
        LambdaQueryWrapper<PracticeMistake> qw = new LambdaQueryWrapper<PracticeMistake>()
                .eq(PracticeMistake::getUserId, uid)
                .eq(paperIdFilter != null, PracticeMistake::getPaperId, paperIdFilter)
                .orderByDesc(PracticeMistake::getCreateTime);
        List<PracticeMistake> list = practiceMistakeMapper.selectList(qw);
        List<PracticeMistakeVO> vos = new ArrayList<>();
        for (PracticeMistake e : list) {
            vos.add(toVo(e));
        }
        attachPaperTopics(uid, vos);
        enrichMistakeOptionsFromPaper(vos);
        return vos;
    }

    /**
     * 从原卷 {@code paper_content} 回填选择题选项（内存中），兼容早期未写入 {@code options_json} 的行；不落库。
     */
    private void enrichMistakeOptionsFromPaper(List<PracticeMistakeVO> vos) {
        if (vos == null || vos.isEmpty()) {
            return;
        }
        Map<Long, Map<Integer, PracticeQuestionVO>> cache = new HashMap<>();
        for (PracticeMistakeVO v : vos) {
            if (v.getPaperId() == null || v.getQuestionNo() == null) {
                continue;
            }
            Long pid = v.getPaperId();
            Map<Integer, PracticeQuestionVO> byNo = cache.computeIfAbsent(pid, this::indexQuestionsByNoForPaper);
            PracticeQuestionVO q = byNo.get(v.getQuestionNo());
            if (q == null) {
                continue;
            }
            if (v.getOptions() == null || v.getOptions().isEmpty()) {
                if (q.getOptions() != null && !q.getOptions().isEmpty()) {
                    v.setOptions(new ArrayList<>(q.getOptions()));
                }
            }
            if (StrUtil.isBlank(v.getCorrectAnswer()) && StrUtil.isNotBlank(q.getAnswer())) {
                String letter = PracticeChoiceAnswer.extractLetter(q.getAnswer());
                v.setCorrectAnswer(StrUtil.isNotBlank(letter) ? letter : q.getAnswer().trim());
            }
        }
    }

    private Map<Integer, PracticeQuestionVO> indexQuestionsByNoForPaper(Long paperId) {
        List<PracticeQuestionVO> qs = practiceService.loadQuestionsForCurrentUserPaper(paperId);
        if (qs == null || qs.isEmpty()) {
            return Map.of();
        }
        Map<Integer, PracticeQuestionVO> m = new HashMap<>();
        for (PracticeQuestionVO q : qs) {
            if (q != null && q.getNo() != null) {
                m.put(q.getNo(), q);
            }
        }
        return m;
    }

    private void attachPaperTopics(Long uid, List<PracticeMistakeVO> vos) {
        if (vos == null || vos.isEmpty()) {
            return;
        }
        Set<Long> paperIds = vos.stream()
                .map(PracticeMistakeVO::getPaperId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (paperIds.isEmpty()) {
            return;
        }
        List<PracticePaper> papers = practicePaperMapper.selectList(new LambdaQueryWrapper<PracticePaper>()
                .eq(PracticePaper::getUserId, uid)
                .in(PracticePaper::getId, paperIds));
        Map<Long, String> topicById = papers.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(
                        PracticePaper::getId,
                        p -> StrUtil.blankToDefault(p.getTopic(), ""),
                        (a, b) -> a));
        for (PracticeMistakeVO v : vos) {
            if (v.getPaperId() != null) {
                v.setPaperTopic(topicById.get(v.getPaperId()));
            }
        }
    }

    private PracticeMistakeVO toVo(PracticeMistake e) {
        PracticeMistakeVO v = new PracticeMistakeVO();
        v.setId(e.getId());
        v.setPaperId(e.getPaperId());
        v.setQuestionNo(e.getQuestionNo());
        v.setQuestionType(e.getQuestionType());
        v.setStem(e.getStem());
        v.setOptions(parseOptionsJson(e.getOptionsJson()));
        v.setUserAnswer(e.getUserAnswer());
        v.setCorrectAnswer(e.getCorrectAnswer());
        v.setScore(e.getScore());
        v.setMaxScore(e.getMaxScore());
        v.setFeedback(e.getFeedback());
        v.setCreateTime(e.getCreateTime());
        return v;
    }

    private List<String> parseOptionsJson(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            return JSONUtil.toList(JSONUtil.parseArray(json), String.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String quoteMultiline(String s) {
        if (StrUtil.isBlank(s)) {
            return "_（空）_";
        }
        return s;
    }
}
