package com.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.blog.dto.ArticlePurchaseDTO;
import com.blog.dto.ArticlePublishDTO;
import com.blog.dto.PageResult;
import com.blog.dto.Result;
import com.blog.dto.vo.ArticleCardVO;
import com.blog.dto.vo.ArticleDetailVO;
import com.blog.dto.vo.ArticlePurchaseRecordVO;
import com.blog.dto.vo.VipCouponOptionVO;
import com.blog.entity.Article;
import com.blog.entity.Category;
import com.blog.entity.User;
import com.blog.mapper.ArticleMapper;
import com.blog.mapper.ArticlePurchaseMapper;
import com.blog.mapper.CategoryMapper;
import com.blog.mapper.UserMapper;
import com.blog.mapper.VoucherOrderMapper;
import com.blog.service.ArticleService;
import com.blog.service.FollowService;
import com.blog.service.IUserService;
import com.blog.utils.RedisCacheClient;
import com.blog.utils.RedisIdWorker;
import com.blog.utils.RedisKeyCleaner;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.springframework.data.redis.core.RedisCallback;

import static com.blog.constants.RedisKeyConstants.CACHE_ARTICLE_DETAIL;
import static com.blog.constants.RedisKeyConstants.CACHE_ARTICLE_LIST;
import static com.blog.constants.RedisKeyConstants.CACHE_USER_TOTAL_LIKES;
import static com.blog.constants.RedisKeyConstants.LOCK_ARTICLE_DETAIL;
import static com.blog.constants.RedisKeyConstants.SET_ARTICLE_LIKED;
import static com.blog.constants.RedisKeyConstants.SET_ARTICLE_READ_USERS;
import static com.blog.constants.RedisKeyConstants.ZSET_FOLLOWING;

@Service
@RequiredArgsConstructor
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper,Article> implements ArticleService {
    private static final int DEFAULT_VIP_PRICE = 666;

    private final ArticleMapper articleMapper;
    private final ArticlePurchaseMapper articlePurchaseMapper;
    private final UserMapper userMapper;
    private final CategoryMapper categoryMapper;
    private final FollowService followService;
    private final IUserService userService;
    private final VoucherOrderMapper voucherOrderMapper;
    private final RedisIdWorker idWorker;
    private final RedisCacheClient cache;
    private final StringRedisTemplate redis;
    private final RedisKeyCleaner redisKeyCleaner;

    /**
     * 发布文章并失效相关缓存。
     */
    @Override
    @Transactional
    public Result<Long> publish(ArticlePublishDTO dto) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        Article a = new Article();
        a.setId(idWorker.nextId("article"));
        a.setUserId(uid);
        a.setCategoryId(dto.getCategoryId());
        a.setTitle(StrUtil.sub(dto.getTitle().trim(), 0, 80));
        a.setContent(dto.getContent());
        a.setCoverUrl(StrUtil.blankToDefault(dto.getCoverUrl(), ""));
        boolean vipVisible = "vip".equalsIgnoreCase(dto.getVisible());
        a.setVisible(vipVisible ? "vip" : "public");
        a.setPrice(vipVisible ? normalizeVipPrice(dto.getPrice()) : 0);
        a.setReadCount(0);
        a.setLikeCount(0);
        a.setCommentCount(0);
        a.setCreateTime(LocalDateTime.now());
        a.setUpdateTime(LocalDateTime.now());
        articleMapper.insert(a);
        // invalidate detail cache if any
        redis.delete(CACHE_ARTICLE_DETAIL + a.getId());
        invalidateArticleListCache();
        return Result.ok(a.getId());
    }

    /**
     * 修改当前登录用户自己的文章并清理缓存。
     */
    @Override
    @Transactional
    public Result<Object> updateMine(Long id, ArticlePublishDTO dto) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        if (id == null) return Result.error(400, "文章不存在");
        Article old = articleMapper.selectById(id);
        if (old == null || (old.getIsDeleted() != null && old.getIsDeleted() == 1)) {
            return Result.error(404, "文章不存在");
        }
        if (!Objects.equals(old.getUserId(), uid)) {
            return Result.error(403, "无权修改他人文章");
        }
        old.setCategoryId(dto.getCategoryId());
        old.setTitle(StrUtil.sub(dto.getTitle().trim(), 0, 80));
        old.setContent(dto.getContent());
        old.setCoverUrl(StrUtil.blankToDefault(dto.getCoverUrl(), ""));
        boolean vipVisible = "vip".equalsIgnoreCase(dto.getVisible());
        old.setVisible(vipVisible ? "vip" : "public");
        old.setPrice(vipVisible ? normalizeVipPrice(dto.getPrice()) : 0);
        old.setUpdateTime(LocalDateTime.now());
        articleMapper.updateById(old);
        redis.delete(CACHE_ARTICLE_DETAIL + id);
        invalidateArticleListCache();
        return Result.ok("更新成功");
    }

    /**
     * 删除当前登录用户自己的文章并清理缓存。
     */
    @Override
    @Transactional
    public Result<Object> deleteMine(Long id) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        if (id == null) return Result.error(400, "文章不存在");
        Article old = articleMapper.selectById(id);
        if (old == null || (old.getIsDeleted() != null && old.getIsDeleted() == 1)) {
            return Result.error(404, "文章不存在");
        }
        if (!Objects.equals(old.getUserId(), uid)) {
            return Result.error(403, "无权删除他人文章");
        }
        lambdaUpdate()
                .eq(Article::getId, id)
                .eq(Article::getIsDeleted, 0)
                .set(Article::getIsDeleted, 1)
                .set(Article::getUpdateTime, LocalDateTime.now())
                .update();
        redis.delete(CACHE_ARTICLE_DETAIL + id);
        redis.delete(SET_ARTICLE_READ_USERS + id);
        invalidateArticleListCache();
        return Result.ok("删除成功");
    }

    /**
     * 查询文章详情，并根据访问者权限处理 VIP 可见性。
     */
    @Override
    public Result<Object> detail(Long id) {
        Long viewerId = viewerIdOrNull();
        Article article = articleMapper.selectById(id);
        if (article == null || (article.getIsDeleted() != null && article.getIsDeleted() == 1)) {
            return Result.error(404, "文章不存在");
        }
        boolean readCountIncreased = increaseReadCount(id, viewerId);
        if (readCountIncreased) {
            // only invalidate caches when a new unique logged-in reader is recorded
            redis.delete(CACHE_ARTICLE_DETAIL + id);
            invalidateArticleListCache();
        }
        boolean viewerVip = isVipViewer(viewerId);
        boolean isOwner = viewerId != null && Objects.equals(viewerId, article.getUserId());
        boolean purchased = hasPurchased(viewerId, id);
        if (isVipArticle(article) && !(viewerVip || isOwner || purchased)) {
            Result<Object> result = detailVo(id);
            if (result == null || result.getCode() == null || result.getCode() != 0 || !(result.getData() instanceof Map<?, ?> data)) {
                return Result.error(403, "该文章仅VIP可见，可开通VIP或单篇购买");
            }
            Object articleObj = data.get("article");
            if (articleObj instanceof ArticleDetailVO vo) {
                vo.setContent("");
                vo.setCanView(false);
                vo.setVipLocked(true);
                vo.setPurchased(false);
                vo.setPrice(normalizeVipPrice(article.getPrice()));
            }
            return Result.of(0, "该文章仅VIP可见，可开通VIP或单篇购买", result.getData());
        }
        Result<Object> result = detailVo(id);
        if (result != null && result.getCode() != null && result.getCode() == 0 && result.getData() instanceof Map<?, ?> data) {
            Object articleObj = data.get("article");
            if (articleObj instanceof ArticleDetailVO vo) {
                vo.setCanView(true);
                vo.setVipLocked(false);
                vo.setPurchased(Boolean.TRUE.equals(purchased) || viewerVip || isOwner);
                if (isVipArticle(article)) {
                    vo.setPrice(normalizeVipPrice(article.getPrice()));
                }
            }
        }
        return result;
    }

    /**
     * 查询首页文章列表（缓存优先），并按当前访问者补充点赞态。
     */
    @Override
    public Result<Object> list(Long categoryId, Long page, Long size) {
        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 10 : Math.max(1, Math.min(30, size));
        Long viewerId = viewerIdOrNull();
        String listCacheKey = CACHE_ARTICLE_LIST + (categoryId == null ? 0 : categoryId) + ":" + p + ":" + s;
        String cached = redis.opsForValue().get(listCacheKey);
        if (StrUtil.isNotBlank(cached)) {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = JSONUtil.toBean(cached, Map.class);
            enrichLikedFlagForViewer(data.get("list"), viewerId);
            return Result.ok(data);
        }

        LambdaQueryWrapper<Article> qw = new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .orderByDesc(Article::getCreateTime);
        applyListColumns(qw);
        if (categoryId != null && categoryId > 0) {
            qw.eq(Article::getCategoryId, categoryId);
        }
        IPage<Article> ip = articleMapper.selectPage(new Page<>(p, s), qw);
        List<ArticleCardVO> vos = toCards(ip.getRecords(), viewerId);

        PageResult<ArticleCardVO> pr = new PageResult<>(p, s, ip.getTotal(), p * s < ip.getTotal(), vos);
        Map<String, Object> data = new HashMap<>();
        data.put("page", pr.getPage());
        data.put("size", pr.getSize());
        data.put("total", pr.getTotal());
        data.put("hasMore", pr.isHasMore());
        data.put("list", pr.getList());
        long ttlSec = 90 + ThreadLocalRandom.current().nextInt(0, 31);
        redis.opsForValue().set(
                Objects.requireNonNull(listCacheKey),
                Objects.requireNonNull(JSONUtil.toJsonStr(data)),
                Objects.requireNonNull(Duration.ofSeconds(ttlSec))
        );
        return Result.ok(data);
    }

    /**
     * 查询当前登录用户自己的文章列表。
     */
    @Override
    public Result<Object> my(Long page, Long size) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        return listByUser(uid, page, size);
    }

    @Override
    public Result<Object> byUser(Long userId, Long page, Long size) {
        if (userId == null || userId <= 0) return Result.error(400, "参数错误");
        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 10 : Math.max(1, Math.min(30, size));
        Long viewerId = viewerIdOrNull();
        boolean viewerVip = isVipViewer(viewerId);

        LambdaQueryWrapper<Article> qw = new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .eq(Article::getUserId, userId)
                .orderByDesc(Article::getCreateTime);
        applyListColumns(qw);
        boolean isSelf = viewerId != null && Objects.equals(viewerId, userId);
        if (!(viewerVip || isSelf)) {
            qw.and(w -> w.ne(Article::getVisible, "vip")
                    .or().isNull(Article::getVisible));
        }
        IPage<Article> ip = articleMapper.selectPage(new Page<>(p, s), qw);
        List<ArticleCardVO> vos = toCards(ip.getRecords(), viewerId);

        Map<String, Object> data = new HashMap<>();
        data.put("page", p);
        data.put("size", s);
        data.put("total", ip.getTotal());
        data.put("hasMore", p * s < ip.getTotal());
        data.put("list", vos);
        return Result.ok(data);
    }

    /**
     * 查询当前登录用户关注作者的文章列表。
     */
    @Override
    public Result<Object> following(Long page, Long size) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        // from redis zset for speed; fall back db if empty
        Set<String> followMembers = redis.opsForZSet().reverseRange(ZSET_FOLLOWING + uid, 0, -1);
        List<String> followIds = followMembers == null ? List.of() : followMembers.stream().toList();
        if (followIds.isEmpty()) {
            // fallback db
            followIds = followService.listFollowingUserIds(uid).stream().map(String::valueOf).toList();
        }

        if (followIds.isEmpty()) {
            Map<String, Object> data = new HashMap<>();
            data.put("page", Math.max(1, page == null ? 1 : page));
            data.put("size", Math.max(1, size == null ? 10 : size));
            data.put("total", 0);
            data.put("hasMore", false);
            data.put("list", List.of());
            return Result.ok(data);
        }

        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 10 : Math.max(1, Math.min(30, size));
        boolean viewerVip = isVipViewer(uid);
        LambdaQueryWrapper<Article> qw = new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .in(Article::getUserId, followIds.stream().map(Long::valueOf).toList())
                .orderByDesc(Article::getCreateTime);
        applyListColumns(qw);
        if (!viewerVip) {
            qw.and(w -> w.ne(Article::getVisible, "vip")
                    .or().isNull(Article::getVisible));
        }
        IPage<Article> ip = articleMapper.selectPage(new Page<>(p, s), qw);
        List<ArticleCardVO> vos = toCards(ip.getRecords(), uid);

        Map<String, Object> data = new HashMap<>();
        data.put("page", p);
        data.put("size", s);
        data.put("total", ip.getTotal());
        data.put("hasMore", p * s < ip.getTotal());
        data.put("list", vos);
        return Result.ok(data);
    }

    /**
     * 查询当前登录用户已购买的文章列表。
     */
    @Override
    public Result<Object> purchased(Long page, Long size) {
        Long uid = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 10 : Math.max(1, Math.min(30, size));
        Long total = articlePurchaseMapper.countPurchasedArticles(uid);
        if (total == null || total <= 0) {
            Map<String, Object> data = new HashMap<>();
            data.put("page", p);
            data.put("size", s);
            data.put("total", 0);
            data.put("hasMore", false);
            data.put("list", List.of());
            return Result.ok(data);
        }

        long offset = (p - 1) * s;
        List<ArticlePurchaseRecordVO> records = articlePurchaseMapper.pagePurchasedArticles(uid, offset, s);
        if (records == null || records.isEmpty()) {
            Map<String, Object> data = new HashMap<>();
            data.put("page", p);
            data.put("size", s);
            data.put("total", total);
            data.put("hasMore", p * s < total);
            data.put("list", List.of());
            return Result.ok(data);
        }

        List<Long> articleIds = records.stream().map(ArticlePurchaseRecordVO::getArticleId).filter(Objects::nonNull).toList();
        LambdaQueryWrapper<Article> purchaseQw = new LambdaQueryWrapper<Article>()
                .in(Article::getId, articleIds)
                .eq(Article::getIsDeleted, 0);
        applyListColumns(purchaseQw);
        Map<Long, Article> articleMap = articleMapper.selectList(purchaseQw).stream()
                .collect(Collectors.toMap(Article::getId, a -> a, (a, b) -> a, LinkedHashMap::new));

        List<Article> orderedArticles = new ArrayList<>();
        List<ArticlePurchaseRecordVO> validRecords = new ArrayList<>();
        for (ArticlePurchaseRecordVO record : records) {
            Article article = articleMap.get(record.getArticleId());
            if (article == null) continue;
            orderedArticles.add(article);
            validRecords.add(record);
        }
        List<ArticleCardVO> list = toCards(orderedArticles, uid);
        for (int i = 0; i < list.size(); i++) {
            ArticlePurchaseRecordVO record = validRecords.get(i);
            ArticleCardVO vo = list.get(i);
            vo.setPurchasedAt(toMillis(record.getPurchasedAt()));
            vo.setPaidAmount(record.getPayAmount() == null ? 0 : record.getPayAmount());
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
     * 获取文章详情 VO，并补充当前访问者的点赞/关注信息。
     */
    public Result<Object> detailVo(Long id) {
        Long viewerId = viewerIdOrNull();

        ArticleDetailVO vo = cache.queryWithMutex(
                CACHE_ARTICLE_DETAIL + id,
                LOCK_ARTICLE_DETAIL + id,
                ArticleDetailVO.class,
                Duration.ofMinutes(20),
                Duration.ofMinutes(2),
                Duration.ofSeconds(10),
                (v) -> loadDetailFromDb(id)
        );

        if (vo == null) return Result.error(404, "文章不存在");

        // enrich viewer-related fields (liked/following) without caching per-user
        if (viewerId != null) {
            String viewer = viewerId.toString();
            vo.setLiked(Boolean.TRUE.equals(redis.opsForSet().isMember(SET_ARTICLE_LIKED + id, Objects.requireNonNull(viewer))));
            Long authorId = vo.getAuthorId();
            vo.setFollowing(authorId != null && redis.opsForZSet().score(ZSET_FOLLOWING + viewerId, Objects.requireNonNull(authorId.toString())) != null);
        } else {
            vo.setLiked(false);
            vo.setFollowing(false);
        }

        Map<String, Object> data = new HashMap<>();
        data.put("article", vo);
        return Result.ok(data);
    }

    /**
     * 从数据库加载文章详情并组装为详情 VO。
     */
    private ArticleDetailVO loadDetailFromDb(Long id) {
        Article a = articleMapper.selectById(id);
        if (a == null || a.getIsDeleted() != null && a.getIsDeleted() == 1) return null;

        User author = userMapper.selectById(a.getUserId());
        Category cat = categoryMapper.selectById(a.getCategoryId());

        ArticleDetailVO vo = new ArticleDetailVO();
        copyBase(vo, a, author, cat);
        vo.setContent(a.getContent());
        vo.setLiked(false);
        vo.setFollowing(false);
        vo.setCanView(true);
        vo.setVipLocked(false);
        vo.setPurchased(false);
        return vo;
    }

    /**
     * 列表查询仅取卡片所需字段，避免拉取 LONGTEXT 正文。
     */
    private void applyListColumns(LambdaQueryWrapper<Article> qw) {
        qw.select(
                Article::getId,
                Article::getUserId,
                Article::getCategoryId,
                Article::getTitle,
                Article::getCoverUrl,
                Article::getVisible,
                Article::getPrice,
                Article::getReadCount,
                Article::getLikeCount,
                Article::getCommentCount,
                Article::getCreateTime
        );
    }

    /**
     * 批量将文章实体转换为卡片 VO，合并作者/分类查询与点赞态补充。
     */
    private List<ArticleCardVO> toCards(List<Article> articles, Long viewerId) {
        if (articles == null || articles.isEmpty()) return List.of();
        Set<Long> userIds = articles.stream().map(Article::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> categoryIds = articles.stream().map(Article::getCategoryId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, User> userMap = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        Map<Long, Category> categoryMap = categoryIds.isEmpty()
                ? Map.of()
                : categoryMapper.selectBatchIds(categoryIds).stream().collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));
        List<ArticleCardVO> vos = articles.stream().map(a -> {
            ArticleCardVO vo = new ArticleCardVO();
            copyBase(vo, a, userMap.get(a.getUserId()), categoryMap.get(a.getCategoryId()));
            vo.setLiked(false);
            return vo;
        }).toList();
        enrichLikedFlagForViewer(vos, viewerId);
        return vos;
    }

    /**
     * 复制文章、作者、分类等基础字段到 VO。
     */
    private void copyBase(ArticleCardVO vo, Article a, User author, Category cat) {
        vo.setId(a.getId());
        vo.setTitle(a.getTitle());
        vo.setIntro(introFromArticle(a));
        vo.setCoverUrl(a.getCoverUrl());
        vo.setCategoryId(a.getCategoryId());
        vo.setCategoryName(cat == null ? "" : cat.getName());
        vo.setAuthorId(a.getUserId());
        vo.setAuthorName(author == null ? "未命名作者" : StrUtil.blankToDefault(author.getNickname(), "未命名作者"));
        vo.setAuthorAvatar(author == null ? "" : StrUtil.blankToDefault(author.getAvatar(), ""));
        vo.setPublishedAt(toMillis(a.getCreateTime()));
        vo.setReadCount(a.getReadCount() == null ? 0 : a.getReadCount());
        vo.setLikeCount(a.getLikeCount() == null ? 0 : a.getLikeCount());
        vo.setVisible(StrUtil.blankToDefault(a.getVisible(), "public"));
        vo.setPrice(isVipArticle(a) ? normalizeVipPrice(a.getPrice()) : 0);
    }

    /**
     * 将本地时间转换为毫秒时间戳。
     */
    private long toMillis(LocalDateTime t) {
        if (t == null) return 0;
        return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /**
     * 列表场景无正文时用标题生成导语。
     */
    private String introFromArticle(Article a) {
        if (a == null) return "新文章";
        if (StrUtil.isNotBlank(a.getContent())) {
            return makeIntro(a.getContent());
        }
        return StrUtil.sub(StrUtil.blankToDefault(a.getTitle(), "新文章"), 0, 48);
    }

    /**
     * 从正文中提取简短导语。
     */
    private String makeIntro(String md) {
        String raw = md == null ? "" : md;
        raw = raw.replaceAll("[#>*`\\n\\r]", " ").trim();
        raw = raw.replaceAll("\\s+", " ");
        return StrUtil.sub(StrUtil.blankToDefault(raw, "新文章"), 0, 48);
    }

    /**
     * 按作者分页查询文章列表。
     */
    private Result<Object> listByUser(Long uid, Long page, Long size) {
        long p = page == null ? 1 : Math.max(1, page);
        long s = size == null ? 10 : Math.max(1, Math.min(30, size));
        LambdaQueryWrapper<Article> qw = new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .eq(Article::getUserId, uid)
                .orderByDesc(Article::getCreateTime);
        applyListColumns(qw);
        IPage<Article> ip = articleMapper.selectPage(new Page<>(p, s), qw);
        List<ArticleCardVO> vos = toCards(ip.getRecords(), uid);

        Map<String, Object> data = new HashMap<>();
        data.put("page", p);
        data.put("size", s);
        data.put("total", ip.getTotal());
        data.put("hasMore", p * s < ip.getTotal());
        data.put("list", vos);
        return Result.ok(data);
    }

    /**
     * 为列表项补充当前访问者的点赞状态。
     */
    @SuppressWarnings("unchecked")
    private void enrichLikedFlagForViewer(Object listObj, Long viewerId) {
        if (viewerId == null || !(listObj instanceof List<?> list) || list.isEmpty()) return;
        String viewer = viewerId.toString();
        List<Long> articleIds = new ArrayList<>();
        List<Object> targets = new ArrayList<>();
        for (Object item : list) {
            Long articleId = null;
            if (item instanceof ArticleCardVO vo) {
                articleId = vo.getId();
            } else if (item instanceof Map<?, ?> raw) {
                articleId = toLong(((Map<String, Object>) raw).get("id"));
            }
            if (articleId != null) {
                articleIds.add(articleId);
                targets.add(item);
            }
        }
        if (articleIds.isEmpty()) return;

        List<Object> likedFlags = redis.executePipelined((RedisCallback<Object>) connection -> {
            byte[] member = viewer.getBytes(StandardCharsets.UTF_8);
            for (Long articleId : articleIds) {
                byte[] key = (SET_ARTICLE_LIKED + articleId).getBytes(StandardCharsets.UTF_8);
                connection.setCommands().sIsMember(key, member);
            }
            return null;
        });

        for (int i = 0; i < targets.size(); i++) {
            boolean liked = i < likedFlags.size() && Boolean.TRUE.equals(likedFlags.get(i));
            Object item = targets.get(i);
            if (item instanceof ArticleCardVO vo) {
                vo.setLiked(liked);
            } else if (item instanceof Map<?, ?> raw) {
                ((Map<String, Object>) raw).put("liked", liked);
            }
        }
    }

    /**
     * 安全地将对象转换为 Long。
     */
    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.longValue();
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * 失效首页文章列表缓存。
     */
    private void invalidateArticleListCache() {
        redisKeyCleaner.deleteByPattern(CACHE_ARTICLE_LIST + "*");
    }

    /**
     * 获取当前访问者 ID，未登录时返回 null。
     */
    private Long viewerIdOrNull() {
        try {
            if (!StpUtil.isLogin()) return null;
            return Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 判断访问者是否为 VIP。
     */
    private boolean isVipViewer(Long viewerId) {
        if (viewerId == null) return false;
        User viewer = userMapper.selectById(viewerId);
        return viewer != null && Boolean.TRUE.equals(viewer.getVipStatus());
    }

    /**
     * 判断文章是否为 VIP 可见文章。
     */
    private boolean isVipArticle(Article article) {
        return "vip".equalsIgnoreCase(StrUtil.blankToDefault(article.getVisible(), "public"));
    }

    /**
     * 文章被访问时阅读数 +1（原子更新）。
     */
    private boolean increaseReadCount(Long articleId, Long viewerId) {
        if (articleId == null || viewerId == null) return false;
        String readUserKey = SET_ARTICLE_READ_USERS + articleId;
        Long added = redis.opsForSet().add(readUserKey, viewerId.toString());
        if (added == null || added <= 0) {
            return false;
        }
        boolean updated = lambdaUpdate()
                .eq(Article::getId, articleId)
                .eq(Article::getIsDeleted, 0)
                .setSql("read_count = IFNULL(read_count, 0) + 1")
                .update();
        if (!updated) {
            redis.opsForSet().remove(readUserKey, viewerId.toString());
            return false;
        }
        return true;
    }

    /**
     * 单篇购买前：价格与可用优惠券。
     */
    @Override
    public Result<Object> purchaseOptions(Long articleId) {
        Long viewerId = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        if (articleId == null) {
            return Result.error(400, "参数错误");
        }
        Article article = articleMapper.selectById(articleId);
        if (article == null || (article.getIsDeleted() != null && article.getIsDeleted() == 1)) {
            return Result.error(404, "文章不存在");
        }
        if (!isVipArticle(article)) {
            return Result.fail("普通文章无需购买");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("articleId", articleId);
        data.put("articleTitle", StrUtil.blankToDefault(article.getTitle(), "未命名文章"));
        data.put("basePrice", normalizeVipPrice(article.getPrice()));
        if (Objects.equals(article.getUserId(), viewerId)) {
            data.put("needNotPay", true);
            data.put("reason", "own");
            data.put("alreadyPurchased", false);
            data.put("coupons", List.of());
            return Result.ok(data);
        }
        if (isVipViewer(viewerId)) {
            data.put("needNotPay", true);
            data.put("reason", "vip");
            data.put("alreadyPurchased", false);
            data.put("coupons", List.of());
            return Result.ok(data);
        }
        if (hasPurchased(viewerId, articleId)) {
            data.put("alreadyPurchased", true);
            data.put("needNotPay", false);
            data.put("coupons", List.of());
            return Result.ok(data);
        }
        data.put("alreadyPurchased", false);
        data.put("needNotPay", false);
        data.put("coupons", userService.listDiscountCouponsForViewer(viewerId));
        return Result.ok(data);
    }

    /**
     * 购买 VIP 文章单篇阅读权限（可选秒杀券抵扣）。
     */
    @Override
    @Transactional
    public Result<Object> purchase(Long articleId, ArticlePurchaseDTO dto) {
        Long viewerId = Long.valueOf(String.valueOf(StpUtil.getLoginId()));
        if (articleId == null) {
            return Result.fail("文章不存在");
        }
        Article article = articleMapper.selectById(articleId);
        if (article == null || (article.getIsDeleted() != null && article.getIsDeleted() == 1)) {
            return Result.error(404, "文章不存在");
        }
        if (!isVipArticle(article)) {
            return Result.fail("普通文章无需购买");
        }
        if (Objects.equals(article.getUserId(), viewerId)) {
            return Result.ok(buildPurchaseResult(0, 0, 0, false, true));
        }
        if (isVipViewer(viewerId)) {
            return Result.ok(buildPurchaseResult(0, 0, 0, false, true));
        }
        if (hasPurchased(viewerId, articleId)) {
            return Result.ok(buildPurchaseResult(0, normalizeVipPrice(article.getPrice()), 0, false, true));
        }

        int basePrice = normalizeVipPrice(article.getPrice());
        Long voucherId = dto == null ? null : dto.getVoucherId();
        int discountInt = 0;
        boolean couponApplied = false;
        if (voucherId != null) {
            List<VipCouponOptionVO> coupons = userService.listDiscountCouponsForViewer(viewerId);
            VipCouponOptionVO selected = coupons.stream()
                    .filter(c -> Objects.equals(c.getVoucherId(), voucherId))
                    .findFirst()
                    .orElse(null);
            if (selected == null) {
                return Result.error(400, "优惠券不可用");
            }
            BigDecimal d = selected.getDiscountAmount() == null ? BigDecimal.ZERO : selected.getDiscountAmount();
            discountInt = Math.min(basePrice, Math.max(0, d.setScale(0, RoundingMode.DOWN).intValue()));
            int consumed = voucherOrderMapper.consumeOneByUserAndVoucher(viewerId, voucherId);
            if (consumed <= 0) {
                return Result.error(400, "优惠券已失效或已被使用");
            }
            couponApplied = true;
        }
        int paidAmount = Math.max(0, basePrice - discountInt);
        int affected = articlePurchaseMapper.insertIgnore(
                idWorker.nextId("article_purchase"),
                viewerId,
                articleId,
                paidAmount
        );
        if (affected <= 0) {
            if (couponApplied) {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            }
            return Result.ok(buildPurchaseResult(0, basePrice, 0, false, true));
        }
        if (affected > 0) {
            redis.delete(CACHE_ARTICLE_DETAIL + articleId);
        }
        return Result.ok(buildPurchaseResult(paidAmount, basePrice, discountInt, couponApplied, true));
    }

    private Map<String, Object> buildPurchaseResult(int paidAmount, int basePrice, int discountInt,
                                                    boolean couponApplied, boolean purchased) {
        Map<String, Object> m = new HashMap<>();
        m.put("purchased", purchased);
        m.put("paidAmount", paidAmount);
        m.put("basePrice", basePrice);
        m.put("discountAmount", discountInt);
        m.put("couponApplied", couponApplied);
        m.put("price", paidAmount);
        return m;
    }

    /**
     * 判断用户是否已购买单篇 VIP 文章。
     */
    private boolean hasPurchased(Long viewerId, Long articleId) {
        if (viewerId == null || articleId == null) return false;
        Integer count = articlePurchaseMapper.countPurchased(viewerId, articleId);
        return count != null && count > 0;
    }

    /**
     * 归一化 VIP 文章价格（最小 1，默认 666）。
     */
    private int normalizeVipPrice(Integer rawPrice) {
        if (rawPrice == null || rawPrice <= 0) return DEFAULT_VIP_PRICE;
        return Math.max(1, rawPrice);
    }

    /**
     * 汇总指定作者文章总点赞数（带5分钟缓存）。
     * 注意：此缓存会在用户点赞/取消点赞时通过{@link LikeServiceImpl}失效。
     */
    @Override
    public Integer sumLikeCountByUserId(Long userId) {
        if (userId == null) return 0;
        String cacheKey = CACHE_USER_TOTAL_LIKES + userId;
        Integer cached = cache.queryWithPassThrough(
                cacheKey,
                Integer.class,
                Duration.ofMinutes(5),
                Duration.ofMinutes(30),
                (v) -> calculateTotalLikesFromDb(userId)
        );
        return cached == null ? 0 : cached;
    }

    /**
     * 从数据库计算用户获赞总数。
     */
    private Integer calculateTotalLikesFromDb(Long userId) {
        Integer total = articleMapper.sumLikeCountByUserId(userId);
        return total == null ? 0 : total;
    }
}
