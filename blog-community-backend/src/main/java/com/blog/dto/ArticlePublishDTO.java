package com.blog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ArticlePublishDTO {
    @NotNull
    private Long categoryId;
    @NotBlank
    private String title;
    private String coverUrl;
    @NotBlank
    private String content;
    private String visible;
    private Integer price;
}
