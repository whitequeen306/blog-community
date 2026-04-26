package com.blog.controller;

import com.blog.dto.Result;
import com.blog.service.SeckillService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/seckill")
@RequiredArgsConstructor
public class SeckillController {
    private final SeckillService seckillService;

    /**
     * 查询秒杀券列表。
     */
    @GetMapping("/list")
    public Result<Object> list() {
        return seckillService.list();
    }

    /**
     * 执行秒杀下单请求。
     */
    @PostMapping("/execute")
    public Result<Object> execute(@RequestBody @Valid ExecuteReq req) {
        return seckillService.execute(req.getVoucherId());
    }

    @Data
    public static class ExecuteReq {
        @NotNull
        private Long voucherId;
    }
}
