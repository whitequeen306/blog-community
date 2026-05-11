package com.blog.service.impl.practice;

import com.blog.constants.PracticeConstants;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class PracticePromptBuilder {
    public String build(String topic,
                        String difficulty,
                        int questionCount,
                        List<String> questionTypes,
                        List<PracticeChunkHit> contexts,
                        boolean includeAnswers) {
        String typeDesc = questionTypes.stream().map(this::typeLabel).collect(Collectors.joining("、"));
        String contextText = contexts == null || contexts.isEmpty()
                ? "无语料片段。"
                : contexts.stream().limit(6).map(c -> "- " + c.getContent()).collect(Collectors.joining("\n"));
        String answerRule = includeAnswers
                ? "每道题必须包含 answer 字段：choice 用选项字母（如 A），judge 用“正确/错误”，short 用简洁答案。"
                : "不要输出答案，禁止出现 answer 字段。";
        return """
                请按要求生成练习题。
                主题：%s
                难度：%s
                总题数：%d
                题型：%s
                输出内容：%s
                输出格式必须是 JSON：
                {
                  "questions":[
                    {"type":"choice|judge|short","stem":"题干","options":["A.xxx","B.xxx","C.xxx","D.xxx"],"answer":"答案"}
                  ]
                }
                要求：
                1) questions 数组长度必须等于总题数；
                2) choice 必须4个选项；
                3) judge 的 options 固定为 ["正确","错误"]；
                4) short 不要 options 字段；
                5) %s
                6) 不要输出 markdown 或解释文本。
                参考语料：
                %s
                """.formatted(topic, difficultyLabel(difficulty), questionCount, typeDesc,
                includeAnswers ? "题目和答案" : "仅题目", answerRule, contextText);
    }

    private String difficultyLabel(String difficulty) {
        if (PracticeConstants.DIFFICULTY_EASY.equalsIgnoreCase(difficulty)) return "简单";
        if (PracticeConstants.DIFFICULTY_HARD.equalsIgnoreCase(difficulty)) return "困难";
        return "适中";
    }

    private String typeLabel(String type) {
        if (PracticeConstants.TYPE_CHOICE.equalsIgnoreCase(type)) return "选择题";
        if (PracticeConstants.TYPE_JUDGE.equalsIgnoreCase(type)) return "判断题";
        return "简答题";
    }
}
