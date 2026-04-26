package com.blog.controller;

import com.blog.dto.Result;
import com.blog.service.LikeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/like")
@RequiredArgsConstructor
public class LikeController {
    private final LikeService likeService;

    /**
     * 点赞/取消点赞切换接口。
     */
    @PostMapping("/toggle")
    public Result<Object> toggle(@RequestBody @Valid LikeToggleReq req) {
        return likeService.toggle(req.getArticleId());
    }

    @Data
    public static class LikeToggleReq {
        @NotNull
        private Long articleId;
    }
}
