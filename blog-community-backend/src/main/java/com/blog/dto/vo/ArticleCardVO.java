package com.blog.dto.vo;

import lombok.Data;

@Data
public class ArticleCardVO {
    private Long id;
    private String title;
    private String intro;
    private String coverUrl;

    private Long categoryId;
    private String categoryName;

    private Long authorId;
    private String authorName;
    private String authorAvatar;

    private Long publishedAt;
    private Integer readCount;
    private Integer likeCount;
    private String visible;
    private Integer price;
    private Long purchasedAt;
    private Integer paidAmount;

    private Boolean liked;
}
