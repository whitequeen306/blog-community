package com.blog.service;

import com.blog.dto.Result;

public interface CategoryService {
    /**
     * 查询分类列表。
     */
    Result<Object> listAll();
}
