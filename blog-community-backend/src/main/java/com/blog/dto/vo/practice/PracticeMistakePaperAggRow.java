package com.blog.dto.vo.practice;

import lombok.Data;

import java.time.LocalDateTime;

/** Mapper 聚合查询行：按试卷统计错题条数与最近一条时间。 */
@Data
public class PracticeMistakePaperAggRow {
    private Long paperId;
    private Long mistakeCount;
    private LocalDateTime lastMistakeTime;
}
