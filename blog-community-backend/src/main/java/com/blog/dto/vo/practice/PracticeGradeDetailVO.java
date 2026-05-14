package com.blog.dto.vo.practice;

import lombok.Data;

@Data
public class PracticeGradeDetailVO {
    private Integer questionIndex;
    private String type;
    private String questionText;
    private String userAnswer;
    private String correctAnswer;
    private Integer score;
    private Integer maxScore;
    private String feedback;
}
