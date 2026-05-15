package com.blog.dto.practice;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class PracticeMistakeBatchExportDTO {
    @NotEmpty(message = "请选择要导出的错题")
    @Size(max = 200, message = "单次最多导出200条")
    private List<Long> ids;
}
