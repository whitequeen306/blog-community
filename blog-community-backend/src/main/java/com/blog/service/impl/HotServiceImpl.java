package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.json.JSONUtil;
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
import java.time.Duration;
import java.util.Collections;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.blog.constants.RedisKeyConstants.ZSET_FOLLOWING;
import static com.blog.constants.RedisKeyConstants.ZSET_HOT_AUTHORS;

@Service
@RequiredArgsConstructor
public class HotServiceImpl implements HotService {
    private static final String LOCK_HOT_AUTHORS_REBUILD = "lock:hot:authors:rebuild";
    private static final String CACHE_HOT_AUTHORS = "cache:hot:authors:";
    private static final Duration HOT_AUTHORS_TTL = Duration.ofMinutes(10);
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
        ensureHotRankCache();

        List<HotAuthorVO> base = loadOrBuildBaseList(lim);
        if (base.isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("list", List.of());
            return Result.ok(empty);
        }

        Long viewer = null;
        try {
            if (StpUtil.isLogin()) viewer = StpUtil.getLoginIdAsLong();
        } catch (Exception ignored) {
        }

        if (viewer != null && base != null) {
            final String key = ZSET_FOLLOWING + viewer;
            base.forEach(a -> {
                Long uid = a.getUserId();
                String member = uid == null ? null : uid.toString();
                boolean following = member != null && redis.opsForZSet().score(key, member) != null;
                a.setFollowing(following);
            });
        }

        Map<String, Object> data = new HashMap<>();
        data.put("list", base == null ? List.of() : base);
        return Result.ok(data);
    }

    /**
     * 缓存旁路：优先读缓存，未命中时回源并写入缓存。
     */
    private List<HotAuthorVO> loadOrBuildBaseList(int limit) {
        String cacheKey = CACHE_HOT_AUTHORS + limit;
        String cached = redis.opsForValue().get(cacheKey);
        if (cached != null && !cached.isBlank()) {
            List<HotAuthorVO> list = JSONUtil.toList(cached, HotAuthorVO.class);
            if (list != null) return list;
        }
        List<HotAuthorVO> base = buildBaseListFromDb(limit);
        redis.opsForValue().set(
                Objects.requireNonNull(cacheKey),
                Objects.requireNonNull(JSONUtil.toJsonStr(base)),
                Objects.requireNonNull(HOT_AUTHORS_TTL)
        );
        return base;
    }

    /**
     * 从 ZSet 取排序，再回源数据库补齐作者资料（仅缓存未命中时触发）。
     */
    private List<HotAuthorVO> buildBaseListFromDb(int limit) {
        Set<String> rank = redis.opsForZSet().reverseRange(ZSET_HOT_AUTHORS, 0, limit - 1);
        if (rank == null || rank.isEmpty()) return Collections.emptyList();

        List<Long> rankedIds = rank.stream().map(Long::valueOf).toList();
        Map<Long, User> userMap = userService.listByIds(rankedIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));
        return rankedIds.stream().map(userMap::get).filter(Objects::nonNull).map(u -> {
            HotAuthorVO vo = new HotAuthorVO();
            String uidMember = Objects.requireNonNull(u.getId()).toString();
            Double score = redis.opsForZSet().score(ZSET_HOT_AUTHORS, Objects.requireNonNull(uidMember));
            int likeCount = score == null ? 0 : Math.max((int) Math.round(score), 0);
            Integer fansCount = followService.countFansByUserId(u.getId());
            vo.setUserId(u.getId());
            vo.setNickname(u.getNickname());
            vo.setAvatar(u.getAvatar());
            vo.setIntro(u.getIntro());
            vo.setVipStatus(BooleanUtil.isTrue(u.getVipStatus()));
            vo.setLikeCount(likeCount);
            vo.setFansCount(fansCount == null ? 0 : fansCount);
            vo.setFollowing(false);
            return vo;
        }).toList();
    }

    /**
     * 热门作者榜兜底初始化：仅在 ZSet 为空时回源数据库重建一次。
     */
    @SuppressWarnings("null")
    private void ensureHotRankCache() {
        Long size = redis.opsForZSet().zCard(ZSET_HOT_AUTHORS);
        if (size != null && size > 0) return;

        Boolean locked = redis.opsForValue().setIfAbsent(
                Objects.requireNonNull(LOCK_HOT_AUTHORS_REBUILD),
                "1",
                Objects.requireNonNull(Duration.ofSeconds(10))
        );
        if (!Boolean.TRUE.equals(locked)) return;
        try {
            Long latest = redis.opsForZSet().zCard(ZSET_HOT_AUTHORS);
            if (latest != null && latest > 0) return;
            rebuildHotRankByLikes();
        } finally {
            redis.delete(LOCK_HOT_AUTHORS_REBUILD);
        }
    }

    /**
     * 按作者文章总点赞数全量重建热门榜分值（仅供缓存缺失时初始化使用）。
     */
    @SuppressWarnings("null")
    private void rebuildHotRankByLikes() {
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
