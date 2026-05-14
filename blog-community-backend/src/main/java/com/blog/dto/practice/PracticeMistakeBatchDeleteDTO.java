package com.blog.dto.practice;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class PracticeMistakeBatchDeleteDTO {
    @NotEmpty(message = "请选择要删除的错题")
    @Size(max = 200, message = "单次最多删除200条")
    private List<Long> ids;
}
