package com.blog.service;

import com.blog.dto.Result;

public interface SeckillService {
    /**
     * 查询秒杀券列表。
     */
    Result<Object> list();

    /**
     * 执行秒杀下单。
     */
    Result<Object> execute(Long voucherId);
}
