package com.blog.dto.vo.practice;

import lombok.Data;

import java.util.List;

@Data
public class PracticeGradeResultVO {
    private Integer totalScore;
    private Integer maxScore;
    private List<PracticeGradeDetailVO> details;
    private String summary;
}
