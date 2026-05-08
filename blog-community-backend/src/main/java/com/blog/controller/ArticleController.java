package com.blog.controller;

import com.blog.dto.ArticlePurchaseDTO;
import com.blog.dto.ArticlePublishDTO;
import com.blog.dto.Result;
import com.blog.service.ArticleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/article")
@RequiredArgsConstructor
public class ArticleController {
    private final ArticleService articleService;

    /**
     * 发布文章。
     */
    @PostMapping("/publish")
    public Result<Long> publish(@RequestBody @Valid ArticlePublishDTO dto) {
        return articleService.publish(dto);
    }

    /**
     * 修改当前登录用户自己的文章。
     */
    @PutMapping("/update/{id}")
    public Result<Object> updateMine(@PathVariable Long id, @RequestBody @Valid ArticlePublishDTO dto) {
        return articleService.updateMine(id, dto);
    }

    /**
     * 删除当前登录用户自己的文章。
     */
    @DeleteMapping("/delete/{id}")
    public Result<Object> deleteMine(@PathVariable Long id) {
        return articleService.deleteMine(id);
    }

    /**
     * 查询文章详情。
     */
    @GetMapping("/detail/{id}")
    public Result<Object> detail(@PathVariable Long id) {
        return articleService.detail(id);
    }

    /**
     * 按分类分页查询首页文章列表。
     */
    @GetMapping("/list")
    public Result<Object> list(@RequestParam(required = false, defaultValue = "0") Long categoryId,
                               @RequestParam(required = false, defaultValue = "1") Long page,
                               @RequestParam(required = false, defaultValue = "10") Long size) {
        return articleService.list(categoryId, page, size);
    }

    /**
     * 分页查询当前登录用户发布的文章。
     */
    @GetMapping("/my")
    public Result<Object> my(@RequestParam(required = false, defaultValue = "1") Long page,
                             @RequestParam(required = false, defaultValue = "10") Long size) {
        return articleService.my(page, size);
    }

    /**
     * 分页查询当前登录用户关注作者的文章。
     */
    @GetMapping("/following")
    public Result<Object> following(@RequestParam(required = false, defaultValue = "1") Long page,
                                    @RequestParam(required = false, defaultValue = "10") Long size) {
        return articleService.following(page, size);
    }

    /**
     * 分页查询指定用户主页文章列表。
     */
    @GetMapping("/user/{id}")
    public Result<Object> byUser(@PathVariable Long id,
                                 @RequestParam(required = false, defaultValue = "1") Long page,
                                 @RequestParam(required = false, defaultValue = "10") Long size) {
        return articleService.byUser(id, page, size);
    }

    /**
     * 分页查询当前登录用户已购买的文章。
     */
    @GetMapping("/purchased")
    public Result<Object> purchased(@RequestParam(required = false, defaultValue = "1") Long page,
                                    @RequestParam(required = false, defaultValue = "10") Long size) {
        return articleService.purchased(page, size);
    }

    /**
     * 单篇购买前：展示价格与可用优惠券。
     */
    @GetMapping("/purchase/options/{id}")
    public Result<Object> purchaseOptions(@PathVariable Long id) {
        return articleService.purchaseOptions(id);
    }

    /**
     * 购买 VIP 文章单篇阅读权限（请求体可选 voucherId）。
     */
    @PostMapping("/purchase/{id}")
    public Result<Object> purchase(@PathVariable Long id, @RequestBody(required = false) ArticlePurchaseDTO dto) {
        return articleService.purchase(id, dto == null ? new ArticlePurchaseDTO() : dto);
    }
}
