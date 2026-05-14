package com.blog.dto.vo.practice;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PracticeMistakeVO {
    private Long id;
    private Long paperId;
    private String paperTopic;
    private Integer questionNo;
    private String questionType;
    private String stem;
    /** 选择题选项（由 options_json 解析）；非选择题可为空 */
    private List<String> options;
    private String userAnswer;
    private String correctAnswer;
    private Integer score;
    private Integer maxScore;
    private String feedback;
    private LocalDateTime createTime;
}
