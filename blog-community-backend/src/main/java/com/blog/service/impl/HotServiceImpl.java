package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.BooleanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.dto.Result;
import com.blog.dto.vo.HotAuthorVO;
import com.blog.entity.User;
import com.blog.service.ArticleService;
import com.blog.service.FollowService;
import com.blog.service.HotService;
import com.blog.service.IUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.blog.constants.RedisKeyConstants.SET_FOLLOWING;
import static com.blog.constants.RedisKeyConstants.ZSET_HOT_AUTHORS;

@Service
@RequiredArgsConstructor
public class HotServiceImpl implements HotService {
    private final IUserService userService;
    private final ArticleService articleService;
    private final FollowService followService;
    private final StringRedisTemplate redis;

    /**
     * 查询热门作者榜，并补充当前登录用户的关注状态。
     */
    @Override
    public Result<Object> hotAuthors(Integer limit) {
        int lim = limit == null ? 10 : Math.max(1, Math.min(10, limit));
        refreshHotRankByLikes();

        Set<String> rank = redis.opsForZSet()
                .reverseRange(ZSET_HOT_AUTHORS, 0, lim - 1);
        if (rank == null || rank.isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("list", List.of());
            return Result.ok(empty);
        }
        List<Long> rankedIds = rank.stream()
                .map(Long::valueOf)
                .toList();
        Map<Long, User> userMap = userService.listByIds(rankedIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        List<HotAuthorVO> base = rankedIds.stream().map(userMap::get).filter(u -> u != null).map(u -> {
            HotAuthorVO vo = new HotAuthorVO();
            Integer likeCount = articleService.sumLikeCountByUserId(u.getId());
            Integer fansCount = followService.countFansByUserId(u.getId());
            vo.setUserId(u.getId());
            vo.setNickname(u.getNickname());
            vo.setAvatar(u.getAvatar());
            vo.setIntro(u.getIntro());
            vo.setVipStatus(BooleanUtil.isTrue(u.getVipStatus()));
            vo.setLikeCount(likeCount == null ? 0 : likeCount);
            vo.setFansCount(fansCount == null ? 0 : fansCount);
            vo.setFollowing(false);
            return vo;
        }).toList();

        Long viewer = null;
        try {
            if (StpUtil.isLogin()) viewer = StpUtil.getLoginIdAsLong();
        } catch (Exception ignored) {
        }

        if (viewer != null && base != null) {
            final String key = SET_FOLLOWING + viewer;
            base.forEach(a -> {
                Long uid = a.getUserId();
                Object member = uid == null ? null : uid.toString();
                boolean following = member != null && Boolean.TRUE.equals(redis.opsForSet().isMember(key, member));
                a.setFollowing(following);
            });
        }

        Map<String, Object> data = new HashMap<>();
        data.put("list", base == null ? List.of() : base);
        return Result.ok(data);
    }

    /**
     * 按作者文章总点赞数重建热门榜分值。
     */
    @SuppressWarnings("null")
    private void refreshHotRankByLikes() {
        redis.delete(ZSET_HOT_AUTHORS);
        List<User> users = userService.list(new LambdaQueryWrapper<User>()
                .eq(User::getIsDeleted, 0));
        if (users.isEmpty()) return;
        users.forEach(u -> {
            int likes = articleService.sumLikeCountByUserId(u.getId());
            redis.opsForZSet().add(ZSET_HOT_AUTHORS, Objects.requireNonNull(u.getId()).toString(), likes);
        });
    }
}
