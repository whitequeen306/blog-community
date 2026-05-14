package com.blog.dto.practice;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class PracticePaperGenerateDTO {
    @NotBlank(message = "请输入出题主题")
    private String topic;

    @Min(value = 1, message = "题目数量至少为1")
    @Max(value = 50, message = "题目数量不能超过50")
    private Integer questionCount;

    @NotEmpty(message = "请至少选择一种题型")
    private List<String> questionTypes;

    /**
     * 各题型数量（key：choice / scenario / short）。须覆盖已选题型且加和等于 questionCount。
     * 不传或为空时，服务端按题型均分总题数。
     */
    private Map<String, Integer> typeCounts;

    @NotBlank(message = "请选择难度")
    private String difficulty;

    /**
     * 是否包含答案（false: 仅题目, true: 题目+答案）
     */
    private Boolean includeAnswers;
}
