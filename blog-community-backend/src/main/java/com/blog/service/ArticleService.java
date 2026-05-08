package com.blog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.blog.dto.ArticlePurchaseDTO;
import com.blog.dto.ArticlePublishDTO;
import com.blog.dto.Result;
import com.blog.entity.Article;

public interface ArticleService extends IService<Article> {
    /**
     * 发布文章。
     */
    Result<Long> publish(ArticlePublishDTO dto);

    /**
     * 修改当前登录用户自己的文章。
     */
    Result<Object> updateMine(Long id, ArticlePublishDTO dto);

    /**
     * 删除当前登录用户自己的文章。
     */
    Result<Object> deleteMine(Long id);

    /**
     * 查询文章详情。
     */
    Result<Object> detail(Long id);

    /**
     * 按分类分页查询文章列表。
     */
    Result<Object> list(Long categoryId, Long page, Long size);

    /**
     * 查询当前登录用户的文章列表。
     */
    Result<Object> my(Long page, Long size);

    /**
     * 查询当前用户关注作者的文章列表。
     */
    Result<Object> following(Long page, Long size);

    /**
     * 查询当前用户已购买的文章列表。
     */
    Result<Object> purchased(Long page, Long size);

    /**
     * 查询指定用户主页文章列表（按当前浏览者权限过滤）。
     */
    Result<Object> byUser(Long userId, Long page, Long size);

    /**
     * 汇总某个作者全部文章的总点赞数。
     */
    Integer sumLikeCountByUserId(Long userId);

    /**
     * 单篇购买前：价格与可用优惠券（需登录）。
     */
    Result<Object> purchaseOptions(Long articleId);

    /**
     * 购买 VIP 文章单篇阅读权限（可选优惠券，模拟支付）。
     */
    Result<Object> purchase(Long articleId, ArticlePurchaseDTO dto);
}
