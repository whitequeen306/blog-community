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
    /** 内部状态码：generating / success / failed */
    private String status;
    /** 中文展示：生成中 / 已完成 / 失败 */
    private String statusLabel;
    private Long fileId;
    private LocalDateTime createTime;
}
