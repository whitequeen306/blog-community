package com.blog.controller;

import com.blog.dto.Result;
import com.blog.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/category")
@RequiredArgsConstructor
public class CategoryController {
    private final CategoryService categoryService;

    /**
     * 查询全部分类（含“全部”默认项）。
     */
    @GetMapping("/list")
    public Result<Object> list() {
        return categoryService.listAll();
    }
}
