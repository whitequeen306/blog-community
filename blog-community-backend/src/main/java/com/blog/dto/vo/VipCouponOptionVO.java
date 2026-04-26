package com.blog.dto.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class VipCouponOptionVO {
    private Long voucherId;
    private String title;
    private String desc;
    private BigDecimal discountAmount;
}
