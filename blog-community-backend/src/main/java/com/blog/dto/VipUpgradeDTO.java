package com.blog.dto;

import lombok.Data;

@Data
public class VipUpgradeDTO {
    /**
     * 可选优惠券 ID（对应 tb_seckill_voucher.voucher_id）。
     */
    private Long voucherId;
}
