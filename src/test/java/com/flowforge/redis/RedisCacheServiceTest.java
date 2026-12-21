package com.flowforge.redis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisCacheServiceTest {

    @Mock CacheManager cacheManager;
    @Mock StringRedisTemplate redisTemplate;
    @Mock ValueOperations<String, String> ops;
    @Mock Cache cache;

    @Test
    void evictAndClearDelegateToTheCache() {
        when(cacheManager.getCache("workflows")).thenReturn(cache);
        RedisCacheService service = new RedisCacheService(cacheManager, redisTemplate);

        service.evict("workflows", 5L);
        service.clear("workflows");

        verify(cache).evict(5L);
        verify(cache).clear();
    }

    @Test
    void redisFailuresAreSwallowed() {
        when(cacheManager.getCache(any())).thenThrow(new RedisConnectionFailureException("down"));
        RedisCacheService service = new RedisCacheService(cacheManager, redisTemplate);

        assertThatCode(() -> { service.evict("x", 1); service.clear("x"); }).doesNotThrowAnyException();
        assertThat(service.get("x", 1, String.class)).isNull();
    }

    @Test
    void lockIsDeniedWhenAlreadyHeldButGrantedWhenRedisIsDown() {
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true).thenReturn(false)
                .thenThrow(new RedisConnectionFailureException("down"));
        RedisCacheService service = new RedisCacheService(cacheManager, redisTemplate);

        assertThat(service.tryLock("k", Duration.ofSeconds(5))).isTrue();
        assertThat(service.tryLock("k", Duration.ofSeconds(5))).isFalse();
        assertThat(service.tryLock("k", Duration.ofSeconds(5))).isTrue(); // fail-open, DB claim is the real guard
    }
}
