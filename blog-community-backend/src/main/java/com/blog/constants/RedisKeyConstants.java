package com.blog.constants;

public class RedisKeyConstants {
    public static final String CODE_KEY = "login:code:";

    public static final String CACHE_CATEGORY_LIST = "cache:category:list";
    public static final String CACHE_ARTICLE_DETAIL = "cache:article:detail:";
    public static final String CACHE_ARTICLE_LIST = "cache:article:list:";

    public static final String LOCK_ARTICLE_DETAIL = "lock:article:detail:";

    public static final String SET_ARTICLE_LIKED = "set:article:liked:"; // articleId -> set(userId)
    public static final String SET_ARTICLE_READ_USERS = "set:article:read:users:"; // articleId -> set(userId)
    public static final String ZSET_FOLLOWING = "zset:following:"; // userId -> zset(targetUserId, score=createTimeMillis)
    public static final String ZSET_HOT_AUTHORS = "zset:hot:authors"; // member=userId, score=hot score

    public static final String SECKILL_STOCK = "seckill:stock:"; // voucherId
    public static final String SECKILL_BEGIN = "seckill:begin:"; // voucherId -> millis
    public static final String SECKILL_END = "seckill:end:"; // voucherId -> millis
    public static final String STREAM_SECKILL_ORDERS = "stream:seckill:orders";

    // User module cache keys
    public static final String CACHE_USER_INFO = "cache:user:info:";           // userId -> UserVO
    public static final String CACHE_USER_PROFILE = "cache:user:profile:";     // userId -> ProfileVO (with isFollowing)
    public static final String CACHE_USER_TOTAL_LIKES = "cache:user:total-likes:"; // userId -> Integer

    // Follow/Fans count cache keys
    public static final String CACHE_FOLLOW_COUNT = "cache:follow:count:";     // userId -> Integer
    public static final String CACHE_FANS_COUNT = "cache:fans:count:";         // userId -> Integer
}
