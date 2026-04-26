package com.blog.dto.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ArticlePurchaseRecordVO {
    private Long articleId;
    private Integer payAmount;
    private LocalDateTime purchasedAt;
}
