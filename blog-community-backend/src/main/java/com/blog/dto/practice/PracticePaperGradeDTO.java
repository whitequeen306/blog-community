package com.blog.dto.practice;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 提交判卷请求。
 * <p>
 * {@code userAnswers}：题号 {@code ->} 用户答案。键为字符串题号（与 {@link com.blog.dto.vo.practice.PracticeQuestionVO#getNo} 对齐），如 {@code "1"}、{@code "2"}。
 * 值为字符串（单行/段落）或为「多小题」结构化对象：{@code Map}（键为小题标识，值为该小题答案字符串），也可用 JSON 数组（元素为 {@code {"key":"a","answer":"..."}} 形态，模型与前端可自行约定）。
 * 后端会以 JSON 片段形式连同标准卷面一并交给判卷模型，并在持久化时将非字符串答案序列化为文本存储。
 */
@Data
public class PracticePaperGradeDTO {
    @NotNull(message = "请提供试卷编号")
    private Long paperId;

    /**
     * 用户作答；不能为空对象（至少要有一题的键）。
     */
    @NotNull(message = "请提交作答内容")
    private Map<String, Object> userAnswers = new LinkedHashMap<>();
}
