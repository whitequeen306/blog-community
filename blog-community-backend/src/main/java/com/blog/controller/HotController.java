package com.blog.controller;

import com.blog.dto.Result;
import com.blog.service.HotService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/hot")
@RequiredArgsConstructor
public class HotController {
    private final HotService hotService;

    /**
     * 查询热门作者榜。
     */
    @GetMapping("/authors")
    public Result<Object> hotAuthors(@RequestParam(required = false, defaultValue = "10") Integer limit) {
        return hotService.hotAuthors(limit);
    }
}
