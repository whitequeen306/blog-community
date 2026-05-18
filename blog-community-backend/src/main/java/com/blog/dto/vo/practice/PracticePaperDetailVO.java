package com.blog.dto.vo.practice;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class PracticePaperDetailVO {
    private Long id;
    private String topic;
    private String difficulty;
    private Integer questionCount;
    private List<String> questionTypes;
    private String status;
    private String statusLabel;
    private Long fileId;
    private String errorMessage;
    private LocalDateTime createTime;
    private List<PracticeQuestionVO> questions;
    /** 是否含参考答案（与生成选项一致） */
    private Boolean includeAnswers;
    /** 是否已判过卷 */
    private Boolean graded;
    /** 上次提交的作答（题号字符串 -> 文本），已判卷时返回 */
    private Map<String, Object> lastUserAnswers;
    /** 上次判卷完整结果，已判卷时返回（含 grading、mistakesPersisted） */
    private PracticeGradeResponseVO lastGrade;
}
