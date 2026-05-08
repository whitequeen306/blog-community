package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.blog.dto.Result;
import com.blog.dto.vo.LikeRecordVO;
import com.blog.entity.Article;
import com.blog.entity.LikeRecord;
import com.blog.mapper.LikeRecordMapper;
import com.blog.service.ArticleService;
import com.blog.service.LikeService;
import com.blog.utils.RedisIdWorker;
import com.blog.utils.RedisKeyCleaner;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

import static com.blog.constants.RedisKeyConstants.CACHE_ARTICLE_DETAIL;
import static com.blog.constants.RedisKeyConstants.CACHE_ARTICLE_LIST;
import static com.blog.constants.RedisKeyConstants.CACHE_USER_TOTAL_LIKES;
import static com.blog.constants.RedisKeyConstants.SET_ARTICLE_LIKED;
import static com.blog.constants.RedisKeyConstants.ZSET_HOT_AUTHORS;
@Service
@RequiredArgsConstructor
public class LikeServiceImpl extends ServiceImpl<LikeRecordMapper,LikeRecord> implements LikeService {
    private static final String CACHE_HOT_AUTHORS = "cache:hot:authors:";
    private final RedisIdWorker idWorker;
    private final StringRedisTemplate redis;
    private final ArticleService articleService;
    private final RedisKeyCleaner redisKeyCleaner;

    /**
     * 点赞与取消点赞切换，并同步点赞集合、热门分值与相关缓存。
     */
    @Override
    @Transactional
    @SuppressWarnings("null")
    public Result<Object> toggle (Long articleId) {
        if (articleId == null || articleId <= 0)
            return Result.error (400, "参数错误");
        Long userId = StpUtil.getLoginIdAsLong ();
        Article a = articleService.getById(articleId);
        if (a == null || (a.getIsDeleted () != null && a.getIsDeleted () == 1))
            return Result.error (404, "文章不存在");
        boolean liked = true;
        String redisKey = SET_ARTICLE_LIKED + articleId;
        String member = Objects.requireNonNull(userId).toString();
        Boolean isLiked = redis.opsForSet ().isMember (redisKey, member);
        if (Boolean.TRUE.equals(isLiked)) {
            //代表已经点赞，应该取消点赞
            lambdaUpdate ().eq (LikeRecord::getArticleId, articleId)
                    .eq (LikeRecord::getUserId, userId)
                    .set (LikeRecord::getIsDeleted, 1)
                    .update ();
            articleService.lambdaUpdate ().eq (Article::getId, articleId)
                    .setSql ("like_count = like_count - 1")
                    .update ();
            Integer likeCount=Math.max (a.getLikeCount ()-1,0);
            redis.opsForSet ().remove (redisKey, member);
            if (a.getUserId() != null) {
                redis.opsForZSet().incrementScore(ZSET_HOT_AUTHORS, Objects.requireNonNull(a.getUserId()).toString(), -1D);
            }
            invalidateHotAuthorsCache();
            invalidateArticleDetailCache(articleId);
            invalidateArticleListCache();
            invalidateUserTotalLikesCache(a.getUserId());
            liked = false;
            LikeRecordVO likeRecordvo = new LikeRecordVO ();
            likeRecordvo.setLiked (liked);
            likeRecordvo.setLikeCount (latestLikeCount(articleId, likeCount));
            return Result.ok (likeRecordvo);
        }
        // 逻辑删除复用：优先恢复历史记录（含已逻辑删除），恢复不到再插入
        int revived = baseMapper.revive(userId, articleId);
        if (revived <= 0) {
            //没有点赞，就实现点赞
            LikeRecord likeRecord = new LikeRecord ();
            likeRecord.setId (idWorker.nextId ("like"));
            likeRecord.setArticleId (articleId);
            likeRecord.setUserId (userId);
            likeRecord.setIsDeleted (0);
            likeRecord.setCreateTime (LocalDateTime.now ());
            save (likeRecord);
        }
        articleService.lambdaUpdate ().eq (Article::getId, articleId)
                .setSql ("like_count = like_count + 1")
                .update ();
        Integer likeCount=Math.max (a.getLikeCount ()+1,0);
        redis.opsForSet ().add (redisKey, member);
        if (a.getUserId() != null) {
            redis.opsForZSet().incrementScore(ZSET_HOT_AUTHORS, Objects.requireNonNull(a.getUserId()).toString(), 1D);
        }
        invalidateHotAuthorsCache();
        invalidateArticleDetailCache(articleId);
        invalidateArticleListCache();
        invalidateUserTotalLikesCache(a.getUserId());
        LikeRecordVO likeRecordvo = new LikeRecordVO ();
        likeRecordvo.setLiked (liked);
        likeRecordvo.setLikeCount (latestLikeCount(articleId, likeCount));
        return Result.ok (likeRecordvo);
    }

    /**
     * 查询文章最新点赞数，避免返回脏值。
     */
    private Integer latestLikeCount(Long articleId, Integer fallback) {
        Article latest = articleService.getById(articleId);
        if (latest == null || latest.getLikeCount() == null) return fallback;
        return Math.max(latest.getLikeCount(), 0);
    }

    /**
     * 删除文章详情缓存。
     */
    private void invalidateArticleDetailCache(Long articleId) {
        if (articleId == null) return;
        redis.delete(CACHE_ARTICLE_DETAIL + articleId);
    }

    /**
     * 删除首页文章列表缓存。
     */
    private void invalidateArticleListCache() {
        redisKeyCleaner.deleteByPattern(CACHE_ARTICLE_LIST + "*");
    }

    /**
     * 失效热门作者榜缓存（写操作后走缓存旁路重建）。
     */
    private void invalidateHotAuthorsCache() {
        redisKeyCleaner.deleteByPattern(CACHE_HOT_AUTHORS + "*");
    }

    /**
     * 失效指定用户的获赞总数缓存。
     */
    private void invalidateUserTotalLikesCache(Long userId) {
        if (userId == null) return;
        redis.delete(CACHE_USER_TOTAL_LIKES + userId);
    }
}
