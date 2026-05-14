package com.blog.dto.vo.practice;

import lombok.Data;

@Data
public class PracticeGradeResponseVO {
    private PracticeGradeResultVO grading;
    private Integer mistakesPersisted;
}
