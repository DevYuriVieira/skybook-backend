package com.skybook.seats.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisSeatLockAdapterTest {

    @Test
    @SuppressWarnings("unchecked")
    void shouldAcquireAndReleaseAtomicallyViaLuaScripts() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RedisSeatLockAdapter adapter = new RedisSeatLockAdapter(redisTemplate, Optional.of(meterRegistry));

        UUID flightId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);
        assertThat(adapter.tryAcquire(flightId, "12A", userId, Duration.ofMinutes(10))).isTrue();

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(0L);
        assertThat(adapter.tryAcquire(flightId, "12A", UUID.randomUUID(), Duration.ofMinutes(10))).isFalse();

        adapter.release(flightId, "12A", userId);
        verify(redisTemplate).execute(any(RedisScript.class), anyList(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldIncrementFallbackMetricWhenRedisIsUnavailable() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RedisSeatLockAdapter adapter = new RedisSeatLockAdapter(redisTemplate, Optional.of(meterRegistry));

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenThrow(new RuntimeException("Redis offline"));

        boolean acquired = adapter.tryAcquire(UUID.randomUUID(), "1A", UUID.randomUUID(), Duration.ofMinutes(5));

        assertThat(acquired).isTrue();
        assertThat(meterRegistry.get("skybook.seat_lock.redis_fallback").counter().count()).isEqualTo(1.0);
    }
}
