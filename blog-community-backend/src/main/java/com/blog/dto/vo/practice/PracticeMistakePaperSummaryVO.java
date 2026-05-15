package com.blog.dto.vo.practice;

import lombok.Data;

import java.time.LocalDateTime;

/** 当前用户错题本中「按试卷」聚合的一条摘要（仅包含有错题的试卷）。 */
@Data
public class PracticeMistakePaperSummaryVO {
    private Long paperId;
    /** 试卷主题（无则空串，前端可展示为未命名） */
    private String paperTopic;
    /** 该卷下当前仍存在的错题条数 */
    private Integer mistakeCount;
    private LocalDateTime lastMistakeTime;
}
