package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.RandomUtil;
import com.blog.mapper.FollowMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.blog.dto.Result;
import com.blog.dto.vo.HotAuthorVO;
import com.blog.entity.Follow;
import com.blog.entity.User;
import com.blog.service.FollowService;
import com.blog.service.IUserService;
import com.blog.utils.RedisIdWorker;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.blog.constants.RedisKeyConstants.CACHE_ARTICLE_LIST;
import static com.blog.constants.RedisKeyConstants.SET_FOLLOWING;

@Service
@RequiredArgsConstructor
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements FollowService {
    private final IUserService userService;
    private final RedisIdWorker idWorker;
    private final StringRedisTemplate redis;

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
        String targetMember = targetUserId.toString();

        // 先尝试取消关注（只操作当前有效记录），命中则直接返回取消
        boolean cancelled = baseMapper.logicalDelete(uid, targetUserId) > 0;
        boolean following;
        if (cancelled) {
            following = false;
            redis.opsForSet().remove(SET_FOLLOWING + uid, targetMember);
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
            redis.opsForSet().add(SET_FOLLOWING + uid, targetMember);
        }
        invalidateArticleListCache();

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
        List<Follow> all = lambdaQuery()
                .eq(Follow::getUserId, uid)
                .eq(Follow::getIsDeleted, 0)
                .orderByDesc(Follow::getCreateTime)
                .list();
        int total = all.size();
        int start = (int) ((p - 1) * s);
        int end = Math.min(total, start + (int) s);
        List<Long> ids = start >= total ? List.of() : all.subList(start, end).stream().map(Follow::getFollowUserId).toList();
        List<User> users = ids.isEmpty() ? List.of() : userService.listByIds(ids);
        List<HotAuthorVO> list = users.stream().map(u -> {
            HotAuthorVO vo = new HotAuthorVO();
            vo.setUserId(u.getId());
            vo.setNickname(u.getNickname());
            vo.setAvatar(u.getAvatar());
            vo.setIntro(u.getIntro());
            vo.setVipStatus(Boolean.TRUE.equals(u.getVipStatus()));
            vo.setLikeCount(u.getLikeCount() == null ? RandomUtil.randomInt(0, 2000) : u.getLikeCount());
            vo.setFansCount(u.getFansCount() == null ? 0 : u.getFansCount());
            vo.setFollowing(true);
            return vo;
        }).toList();

        Map<String, Object> data = new HashMap<>();
        data.put("page", p);
        data.put("size", s);
        data.put("total", total);
        data.put("hasMore", p * s < total);
        data.put("list", list);
        return Result.ok(data);
    }

    /**
     * 统计指定用户关注人数。
     */
    @Override
    public Integer countFollowingByUserId(Long userId) {
        if (userId == null) return 0;
        return Math.toIntExact(lambdaQuery()
                .eq(Follow::getUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .count());
    }

    /**
     * 统计指定用户粉丝人数。
     */
    @Override
    public Integer countFansByUserId(Long userId) {
        if (userId == null) return 0;
        return Math.toIntExact(lambdaQuery()
                .eq(Follow::getFollowUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .count());
    }

    /**
     * 查询指定用户关注用户 ID 列表。
     */
    @Override
    public List<Long> listFollowingUserIds(Long userId) {
        if (userId == null) return List.of();
        return lambdaQuery()
                .eq(Follow::getUserId, userId)
                .eq(Follow::getIsDeleted, 0)
                .list()
                .stream()
                .map(Follow::getFollowUserId)
                .toList();
    }

    /**
     * 失效首页文章列表缓存。
     */
    private void invalidateArticleListCache() {
        Set<String> keys = redis.keys(CACHE_ARTICLE_LIST + "*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }
}
