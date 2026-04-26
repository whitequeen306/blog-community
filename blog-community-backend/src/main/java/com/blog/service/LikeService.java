package com.blog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.blog.dto.Result;
import com.blog.entity.LikeRecord;

public interface LikeService extends IService<LikeRecord> {
    /**
     * 点赞/取消点赞切换。
     */
    Result<Object> toggle(Long articleId);
}
