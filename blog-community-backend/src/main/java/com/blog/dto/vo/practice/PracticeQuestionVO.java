package com.blog.dto.vo.practice;

import lombok.Data;

import java.util.List;

@Data
public class PracticeQuestionVO {
    private Integer no;
    private String type;
    private String stem;
    private List<String> options;
    private String answer;
}
