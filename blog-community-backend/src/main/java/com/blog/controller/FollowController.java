package com.blog.controller;

import com.blog.dto.Result;
import com.blog.service.FollowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/follow")
@RequiredArgsConstructor
public class FollowController {
    private final FollowService followService;

    /**
     * 关注/取关切换接口。
     */
    @PostMapping("/toggle")
    public Result<Object> toggle(@RequestBody @Valid FollowToggleReq req) {
        return followService.toggle(req.getTargetUserId());
    }

    @Data
    public static class FollowToggleReq {
        @NotNull
        private Long targetUserId;
    }
}
