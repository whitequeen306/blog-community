package com.blog.dto.practice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PracticeCorpusIngestDTO {
    @NotBlank(message = "语料标题不能为空")
    private String title;

    @NotNull(message = "请指定文件ID")
    private Long sourceFileId;
}
