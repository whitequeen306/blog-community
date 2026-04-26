package com.blog.utils;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.json.JSONUtil;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.List;

/**
 * Cache client with:
 * 1) cache pass-through + empty cache
 * 2) mutex rebuild to prevent breakdown
 * 3) TTL jitter
 */
@Component
public class RedisCacheClient {
    private final StringRedisTemplate redis;

    /**
     * 构造缓存客户端。
     */
    public RedisCacheClient(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * 通用缓存穿透查询：命中缓存直接返回，未命中回源并写缓存。
     */
    public <R> R queryWithPassThrough(
            String key,
            Class<R> type,
            Duration ttl,
            Duration emptyTtl,
            Function<Void, R> dbFallback
    ) {
        String json = redis.opsForValue().get(key);
        if (json != null) {
            if (json.isEmpty()) return null;
            return JSONUtil.toBean(json, type);
        }

        R r = dbFallback.apply(null);
        if (r == null) {
            redis.opsForValue().set(key, "", emptyTtl.toSeconds(), TimeUnit.SECONDS);
            return null;
        }
        redis.opsForValue().set(key, JSONUtil.toJsonStr(r), jitter(ttl).toSeconds(), TimeUnit.SECONDS);
        return r;
    }

    /**
     * 列表类型缓存穿透查询。
     */
    public <T> List<T> queryListWithPassThrough(
            String key,
            Class<T> elementType,
            Duration ttl,
            Function<Void, List<T>> dbFallback
    ) {
        String json = redis.opsForValue().get(key);
        if (json != null) {
            return JSONUtil.toList(JSONUtil.parseArray(json), elementType);
        }
        List<T> list = dbFallback.apply(null);
        if (list == null) list = List.of();
        redis.opsForValue().set(key, JSONUtil.toJsonStr(list), jitter(ttl).toSeconds(), TimeUnit.SECONDS);
        return list;
    }

    /**
     * 互斥锁方案查询，避免缓存击穿。
     */
    public <R> R queryWithMutex(
            String key,
            String lockKey,
            Class<R> type,
            Duration ttl,
            Duration emptyTtl,
            Duration lockTtl,
            Function<Void, R> dbFallback
    ) {
        String json = redis.opsForValue().get(key);
        if (json != null) {
            if (json.isEmpty()) return null;
            return JSONUtil.toBean(json, type);
        }

        boolean locked = tryLock(lockKey, lockTtl);
        try {
            if (!locked) {
                // short sleep and retry once
                sleep(50);
                String j2 = redis.opsForValue().get(key);
                if (j2 != null) {
                    if (j2.isEmpty()) return null;
                    return JSONUtil.toBean(j2, type);
                }
            }

            R r = dbFallback.apply(null);
            if (r == null) {
                redis.opsForValue().set(key, "", emptyTtl.toSeconds(), TimeUnit.SECONDS);
                return null;
            }
            redis.opsForValue().set(key, JSONUtil.toJsonStr(r), jitter(ttl).toSeconds(), TimeUnit.SECONDS);
            return r;
        } finally {
            if (locked) unlock(lockKey);
        }
    }

    /**
     * 逻辑过期查询：过期后异步重建，先返回旧值。
     */
    public <R> R queryWithLogicalExpire(
            String key,
            String lockKey,
            Class<R> type,
            Duration ttl,
            Duration lockTtl,
            Function<Void, R> dbFallback,
            Runnable asyncRebuild
    ) {
        String json = redis.opsForValue().get(key);
        if (json == null) return null;
        var obj = JSONUtil.parseObj(json);
        long expireAt = obj.getLong("expireAt", 0L);
        R data = obj.get("data", type);
        if (expireAt <= 0) return data;
        if (System.currentTimeMillis() < expireAt) return data;

        if (tryLock(lockKey, lockTtl)) {
            try {
                asyncRebuild.run();
            } finally {
                unlock(lockKey);
            }
        }
        return data;
    }

    /**
     * 以逻辑过期结构写入缓存。
     */
    public <R> void setWithLogicalExpire(String key, R data, Duration ttl) {
        RedisData<R> d = new RedisData<>(data, System.currentTimeMillis() + ttl.toMillis());
        redis.opsForValue().set(key, JSONUtil.toJsonStr(d));
    }

    /**
     * 尝试获取互斥锁。
     */
    private boolean tryLock(String key, Duration ttl) {
        Boolean ok = redis.opsForValue().setIfAbsent(key, "1", ttl.toSeconds(), TimeUnit.SECONDS);
        return Boolean.TRUE.equals(ok);
    }

    /**
     * 释放互斥锁。
     */
    private void unlock(String key) {
        redis.delete(key);
    }

    /**
     * 给缓存 TTL 增加随机抖动，减少雪崩风险。
     */
    private Duration jitter(Duration ttl) {
        long sec = ttl.toSeconds();
        if (sec <= 10) return ttl;
        long delta = Math.min(30, sec / 10);
        return Duration.ofSeconds(sec + RandomUtil.randomLong(0, delta + 1));
    }

    /**
     * 休眠工具方法，处理中断标记。
     */
    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
/**
 * 逻辑过期结构
 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RedisData<T> {
        private T data;
        private Long expireAt;
    }
}
