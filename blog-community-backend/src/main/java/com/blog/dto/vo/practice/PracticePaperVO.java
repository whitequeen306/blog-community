package com.blog.dto.vo.practice;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PracticePaperVO {
    private Long id;
    private String topic;
    private String difficulty;
    private Integer questionCount;
    private List<String> questionTypes;
    /** 生成时是否勾选「题目+答案」 */
    private Boolean includeAnswers;
    /** 是否已提交过判卷（有归档记录） */
    private Boolean graded;
    private String status;
    private Long fileId;
    private LocalDateTime createTime;
}
