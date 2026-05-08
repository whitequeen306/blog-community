package com.blog.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 使用 SCAN 按模式删除键，避免 KEYS 阻塞 Redis。
 */
@Component
@RequiredArgsConstructor
public class RedisKeyCleaner {
    private static final int DEFAULT_SCAN_COUNT = 200;
    private static final int DEFAULT_DELETE_BATCH = 200;

    private final StringRedisTemplate redis;

    public long deleteByPattern(String pattern) {
        return deleteByPattern(pattern, DEFAULT_SCAN_COUNT, DEFAULT_DELETE_BATCH);
    }

    public long deleteByPattern(String pattern, int scanCount, int deleteBatchSize) {
        Long deleted = redis.execute((RedisCallback<Long>) connection -> scanAndDelete(connection, pattern, scanCount, deleteBatchSize));
        return deleted == null ? 0L : deleted;
    }

    private long scanAndDelete(RedisConnection connection, String pattern, int scanCount, int deleteBatchSize)
            throws DataAccessException {
        ScanOptions options = ScanOptions.scanOptions()
                .match(pattern)
                .count(Math.max(1, scanCount))
                .build();
        long deleted = 0L;
        List<byte[]> batch = new ArrayList<>(Math.max(1, deleteBatchSize));
        try (Cursor<byte[]> cursor = connection.scan(options)) {
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= deleteBatchSize) {
                    deleted += deleteBatch(connection, batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                deleted += deleteBatch(connection, batch);
            }
        }
        return deleted;
    }

    private long deleteBatch(RedisConnection connection, List<byte[]> keys) {
        Long rows = connection.del(keys.toArray(new byte[0][]));
        return rows == null ? 0L : rows;
    }
}
