package com.flowforge.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Programmatic access to Redis for things annotations cannot express: clearing a whole cache and
 * a best-effort distributed lock. Every method swallows Redis failures (SQL Server is the source of truth).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisCacheService {

    private final CacheManager cacheManager;
    private final StringRedisTemplate redisTemplate;

    public void evict(String cacheName, Object key) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.evict(key);
            }
        } catch (RuntimeException e) {
            log.warn("Could not evict {}::{} : {}", cacheName, key, e.getMessage());
        }
    }

    public void clear(String cacheName) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.clear();
            }
        } catch (RuntimeException e) {
            log.warn("Could not clear cache {} : {}", cacheName, e.getMessage());
        }
    }

    public <T> T get(String cacheName, Object key, Class<T> type) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            return cache == null ? null : cache.get(key, type);
        } catch (RuntimeException e) {
            log.warn("Could not read {}::{} : {}", cacheName, key, e.getMessage());
            return null;
        }
    }

    public boolean isAvailable() {
        try {
            var factory = redisTemplate.getConnectionFactory();
            if (factory == null) {
                return false;
            }
            try (var connection = factory.getConnection()) {
                return "PONG".equalsIgnoreCase(connection.ping());
            }
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Best-effort lock (SET NX EX). Returns true when the lock was taken <b>or when Redis is unavailable</b>:
     * correctness never depends on it, the database claim in the consumer is the real guard.
     */
    public boolean tryLock(String key, Duration ttl) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent("flowforge:lock:" + key, "1", ttl));
        } catch (RuntimeException e) {
            log.warn("Redis lock unavailable for {} ({}), continuing without it", key, e.getMessage());
            return true;
        }
    }

    public void unlock(String key) {
        try {
            redisTemplate.delete("flowforge:lock:" + key);
        } catch (RuntimeException e) {
            log.debug("Could not release lock {}: {}", key, e.getMessage());
        }
    }
}
