package com.blog.dto.vo.practice;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PracticePaperDetailVO {
    private Long id;
    private String topic;
    private String difficulty;
    private Integer questionCount;
    private List<String> questionTypes;
    private String status;
    private Long fileId;
    private String errorMessage;
    private LocalDateTime createTime;
    private List<PracticeQuestionVO> questions;
}
