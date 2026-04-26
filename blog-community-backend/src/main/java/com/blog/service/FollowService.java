package com.blog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.blog.dto.Result;
import com.blog.entity.Follow;

import java.util.List;

public interface FollowService extends IService<Follow> {
    /**
     * 关注/取关切换。
     */
    Result<Object> toggle(Long targetUserId);

    /**
     * 查询当前用户关注列表。
     */
    Result<Object> list(Long page, Long size);

    /**
     * 统计用户关注数。
     */
    Integer countFollowingByUserId(Long userId);

    /**
     * 统计用户粉丝数。
     */
    Integer countFansByUserId(Long userId);

    /**
     * 查询用户关注的用户 ID 列表。
     */
    List<Long> listFollowingUserIds(Long userId);
}
