package com.blog.dto.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SeckillVO {
    private Long voucherId;
    private String title;
    private String desc;
    private BigDecimal price;
    private BigDecimal originalPrice;
    private Integer stock;
    private String coverUrl;
    private Long beginAt;
    private Long endsAt;
    private Boolean purchased;
}
