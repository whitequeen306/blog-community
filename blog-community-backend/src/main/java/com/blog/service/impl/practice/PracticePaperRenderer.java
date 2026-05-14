package com.blog.service.impl.practice;

import cn.hutool.core.util.StrUtil;
import com.blog.dto.vo.practice.PracticeQuestionVO;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class PracticePaperRenderer {
    public byte[] renderMarkdown(String topic, String difficulty, List<PracticeQuestionVO> questions, boolean includeAnswers) {
        StringBuilder sb = new StringBuilder();
        sb.append("# AI练习室试卷\n\n");
        sb.append("- 主题：").append(topic).append('\n');
        sb.append("- 难度：").append(difficulty).append('\n');
        sb.append("- 题量：").append(questions.size()).append("\n\n");
        int no = 1;
        for (PracticeQuestionVO q : questions) {
            sb.append(no).append(". [").append(PracticePromptBuilder.typeLabelCn(StrUtil.blankToDefault(q.getType(), ""))).append("] ").append(q.getStem()).append('\n');
            if (q.getOptions() != null && !q.getOptions().isEmpty()) {
                for (String op : q.getOptions()) {
                    sb.append("   - ").append(op).append('\n');
                }
            }
            if (includeAnswers && q.getAnswer() != null && !q.getAnswer().isBlank()) {
                sb.append("   - 答案：").append(q.getAnswer()).append('\n');
            }
            sb.append('\n');
            no++;
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
}
