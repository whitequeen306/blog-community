package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.blog.mapper.FollowMapper;
import com.blog.mapper.ArticleMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.blog.dto.Result;
import com.blog.dto.vo.FollowAuthorVO;
import com.blog.entity.Article;
import com.blog.entity.Follow;
import com.blog.entity.User;
import com.blog.service.FollowService;
import com.blog.service.IUserService;
import com.blog.utils.RedisIdWorker;
import com.blog.utils.RedisKeyCleaner;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static com.blog.constants.RedisKeyConstants.CACHE_ARTICLE_LIST;
import static com.blog.constants.RedisKeyConstants.CACHE_FANS_COUNT;
import static com.blog.constants.RedisKeyConstants.CACHE_FOLLOW_COUNT;
import static com.blog.constants.RedisKeyConstants.ZSET_FOLLOWING;

@Service
@RequiredArgsConstructor
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements FollowService {
    private static final String CACHE_HOT_AUTHORS = "cache:hot:authors:";
    private static final long DELAY_DELETE_MS = 300;
    private final IUserService userService;
    private final ArticleMapper articleMapper;
    private final RedisIdWorker idWorker;
    private final StringRedisTemplate redis;
    private final RedisKeyCleaner redisKeyCleaner;

    /**
     * 统计指定用户关注人数（带5分钟缓存）。
     */
    @Override
    public Integer countFollowingByUserId(Long userId) {
        if (userId == null) return 0;
        String cacheKey = CACHE_FOLLOW_COUNT + userId;
        String cachedStr = redis.opsForValue().get(cacheKey);
        if (cachedStr != null && !cachedStr.isBlank()) {
            try {
                return Integer.parseInt(cachedStr.trim());
            } catch (NumberFormatException ignored) {
                redis.delete(cacheKey);
            }
        }
        int count = Math.toIntExact(lambdaQuery()
                .eq(Follow::getUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .count());
        redis.opsForValue().set(cacheKey, String.valueOf(count), Duration.ofMinutes(5));
        return count;
    }

    /**
     * 统计指定用户粉丝人数（带5分钟缓存）。
     */
    @Override
    public Integer countFansByUserId(Long userId) {
        if (userId == null) return 0;
        String cacheKey = CACHE_FANS_COUNT + userId;
        String cachedStr = redis.opsForValue().get(cacheKey);
        if (cachedStr != null && !cachedStr.isBlank()) {
            try {
                return Integer.parseInt(cachedStr.trim());
            } catch (NumberFormatException ignored) {
                redis.delete(cacheKey);
            }
        }
        int count = Math.toIntExact(lambdaQuery()
                .eq(Follow::getFollowUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .count());
        redis.opsForValue().set(cacheKey, String.valueOf(count), Duration.ofMinutes(5));
        return count;
    }

    /**
     * 关注与取关的切换逻辑，并同步 Redis 关注集合。
     */
    @Override
    @Transactional
    @SuppressWarnings("null")
    public Result<Object> toggle(Long targetUserId) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        if (targetUserId == null || targetUserId <= 0) return Result.error(400, "参数错误");
        if (uid.equals(targetUserId)) return Result.error(400, "不能关注自己");
        invalidateFollowingSetCache(uid);

        // 先尝试取消关注（只操作当前有效记录），命中则直接返回取消
        boolean cancelled = baseMapper.logicalDelete(uid, targetUserId) > 0;
        boolean following;
        if (cancelled) {
            following = false;
        } else {
            // 否则执行关注：优先恢复历史记录（含已逻辑删除），恢复不到再插入
            boolean revived = baseMapper.revive(uid, targetUserId) > 0;
            if (!revived) {
                Follow f = new Follow();
                f.setId(idWorker.nextId("follow"));
                f.setUserId(uid);
                f.setFollowUserId(targetUserId);
                f.setCreateTime(LocalDateTime.now());
                f.setIsDeleted(0);
                save(f);
            }
            following = true;
        }
        invalidateFollowingSetCache(uid);
        delayedInvalidateFollowingSetCache(uid);
        invalidateArticleListCache();
        invalidateHotAuthorsCache();
        // 清除双方计数缓存（自己的关注数、对方的粉丝数）
        invalidateFollowCountCache(uid);
        invalidateFansCountCache(targetUserId);

        Map<String, Object> data = new HashMap<>();
        data.put("following", following);
        return Result.ok(data);
    }

    /**
     * 分页查询当前用户关注列表。
     */
    @Override
    public Result<Object> list(Long page, Long size) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 10 : Math.max(1, Math.min(30, size));
        List<Long> allIds = listFollowingUserIds(uid);
        int total = allIds.size();
        int start = (int) ((p - 1) * s);
        int end = Math.min(total, start + (int) s);
        List<Long> ids = start >= total ? List.of() : allIds.subList(start, end);
        List<User> users = ids.isEmpty() ? List.of() : userService.listByIds(ids);
        Map<Long, User> userMap = new HashMap<>();
        users.forEach(u -> userMap.put(u.getId(), u));

        List<FollowAuthorVO> list = new ArrayList<>();
        for (Long followUserId : ids) {
            User u = userMap.get(followUserId);
            if (u == null) continue;
            FollowAuthorVO vo = new FollowAuthorVO();
            vo.setUserId(u.getId());
            vo.setNickname(u.getNickname());
            vo.setAvatar(u.getAvatar());
            vo.setIntro(u.getIntro());
            vo.setVipStatus(Boolean.TRUE.equals(u.getVipStatus()));
            Integer likeCount = articleMapper.sumLikeCountByUserId(u.getId());
            vo.setLikeCount(likeCount == null ? 0 : likeCount);
            vo.setFansCount(countFansByUserId(u.getId()));
            vo.setFollowing(true);
            Article top = articleMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Article>()
                    .eq(Article::getUserId, u.getId())
                    .eq(Article::getIsDeleted, 0)
                    .orderByDesc(Article::getLikeCount)
                    .orderByDesc(Article::getCreateTime)
                    .last("LIMIT 1")
            );
            if (top != null) {
                vo.setTopArticleId(top.getId());
                vo.setTopArticleTitle(top.getTitle());
            }
            list.add(vo);
        }

        Map<String, Object> data = new HashMap<>();
        data.put("page", p);
        data.put("size", s);
        data.put("total", total);
        data.put("hasMore", p * s < total);
        data.put("list", list);
        return Result.ok(data);
    }

    /**
     * 查询指定用户关注用户 ID 列表。
     */
    @Override
    public List<Long> listFollowingUserIds(Long userId) {
        if (userId == null) return List.of();
        String key = ZSET_FOLLOWING + userId;
        Boolean hasKey = redis.hasKey(key);
        if (Boolean.TRUE.equals(hasKey)) {
            Set<String> members = redis.opsForZSet().reverseRange(key, 0, -1);
            if (members == null || members.isEmpty()) return List.of();
            return members.stream().map(Long::valueOf).toList();
        }

        List<Long> ids = lambdaQuery()
                .eq(Follow::getUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .list()
                .stream()
                .map(Follow::getFollowUserId)
                .toList();
        if (!ids.isEmpty()) {
            List<Follow> all = lambdaQuery()
                    .eq(Follow::getUserId, userId)
                    .eq(Follow::getIsDeleted, 0)
                    .orderByDesc(Follow::getCreateTime)
                    .list();
            all.forEach(f -> {
                if (f.getFollowUserId() == null || f.getCreateTime() == null) return;
                redis.opsForZSet().add(
                        java.util.Objects.requireNonNull(key),
                        java.util.Objects.requireNonNull(f.getFollowUserId().toString()),
                        f.getCreateTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                );
            });
        }
        return ids;
    }

    /**
     * 失效首页文章列表缓存。
     */
    private void invalidateArticleListCache() {
        redisKeyCleaner.deleteByPattern(CACHE_ARTICLE_LIST + "*");
    }

    /**
     * 失效热门作者榜缓存（关注关系变更会影响粉丝数）。
     */
    private void invalidateHotAuthorsCache() {
        redisKeyCleaner.deleteByPattern(CACHE_HOT_AUTHORS + "*");
    }

    private void invalidateFollowingSetCache(Long userId) {
        if (userId == null) return;
        redis.delete(ZSET_FOLLOWING + userId);
    }

    private void delayedInvalidateFollowingSetCache(Long userId) {
        if (userId == null) return;
        CompletableFuture.runAsync(() -> {
            try {
                TimeUnit.MILLISECONDS.sleep(DELAY_DELETE_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            invalidateFollowingSetCache(userId);
        });
    }

    /**
     * 失效指定用户的关注计数缓存。
     */
    private void invalidateFollowCountCache(Long userId) {
        if (userId == null) return;
        redis.delete(CACHE_FOLLOW_COUNT + userId);
    }

    /**
     * 失效指定用户的粉丝计数缓存。
     */
    private void invalidateFansCountCache(Long userId) {
        if (userId == null) return;
        redis.delete(CACHE_FANS_COUNT + userId);
    }
}
