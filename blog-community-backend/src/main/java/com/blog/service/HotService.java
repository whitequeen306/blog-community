package com.blog.service;

import com.blog.dto.Result;

public interface HotService {
    /**
     * 查询热门作者榜。
     */
    Result<Object> hotAuthors(Integer limit);
}
