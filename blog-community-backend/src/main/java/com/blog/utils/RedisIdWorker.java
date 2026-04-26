package com.blog.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Component
public class RedisIdWorker {
    private static final long BEGIN_TIMESTAMP = 1704067200L; // 2024-01-01 00:00:00
    private static final int COUNT_BITS = 32;

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 构造 ID 生成器。
     */
    public RedisIdWorker(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 生成全局唯一 ID（时间戳 + 当日自增序列）。
     */
    public long nextId(String keyPrefix) {
        long nowSecond = LocalDateTime.now().toEpochSecond(ZoneOffset.UTC);
        long timestamp = nowSecond - BEGIN_TIMESTAMP;
        String date = LocalDateTime.now().toLocalDate().toString();
        Long count = stringRedisTemplate.opsForValue().increment("icr:" + keyPrefix + ":" + date);
        long sequence = (count == null ? 0L : count);
        return (timestamp << COUNT_BITS) | sequence;
    }
}
