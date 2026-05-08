package com.blog.dto;

import lombok.Data;

@Data
public class ArticlePurchaseDTO {
    /**
     * 可选：秒杀券 ID（与 VIP 开通页同源，抵扣单篇价格）。
     */
    private Long voucherId;
}
