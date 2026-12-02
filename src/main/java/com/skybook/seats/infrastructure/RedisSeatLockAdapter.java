package com.skybook.seats.infrastructure;

import com.skybook.seats.domain.SeatLockPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisSeatLockAdapter implements SeatLockPort {

    private static final Logger log = LoggerFactory.getLogger(RedisSeatLockAdapter.class);
    private static final String KEY_PREFIX = "skybook:seat-hold:";

    private static final DefaultRedisScript<Long> ACQUIRE_OR_RENEW_SCRIPT = new DefaultRedisScript<>(
            """
            local current = redis.call('get', KEYS[1])
            if (not current) or (current == ARGV[1]) then
              redis.call('set', KEYS[1], ARGV[1], 'PX', tonumber(ARGV[2]))
              return 1
            end
            return 0
            """,
            Long.class
    );

    private static final DefaultRedisScript<Long> COMPARE_AND_DELETE_SCRIPT = new DefaultRedisScript<>(
            """
            if redis.call('get', KEYS[1]) == ARGV[1] then
              return redis.call('del', KEYS[1])
            end
            return 0
            """,
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final Counter fallbackCounter;

    public RedisSeatLockAdapter(StringRedisTemplate redisTemplate, Optional<MeterRegistry> meterRegistry) {
        this.redisTemplate = redisTemplate;
        this.fallbackCounter = meterRegistry
                .map(registry -> Counter.builder("skybook.seat_lock.redis_fallback")
                        .description("Seat lock acquisitions that fell back to PostgreSQL row locks")
                        .register(registry))
                .orElse(null);
    }

    @Override
    public boolean tryAcquire(UUID flightId, String seatNumber, UUID userId, Duration ttl) {
        String key = buildKey(flightId, seatNumber);
        String owner = userId.toString();
        String ttlMillis = String.valueOf(Math.max(1_000L, ttl.toMillis()));
        try {
            Long result = redisTemplate.execute(ACQUIRE_OR_RENEW_SCRIPT, List.of(key), owner, ttlMillis);
            return Long.valueOf(1L).equals(result);
        } catch (RuntimeException ex) {
            // PostgreSQL SELECT FOR UPDATE remains authoritative if Redis is temporarily unreachable
            if (fallbackCounter != null) {
                fallbackCounter.increment();
            }
            log.warn("Redis seat lock unavailable for key {}; falling back to PostgreSQL row lock", key);
            return true;
        }
    }

    @Override
    public void release(UUID flightId, String seatNumber, UUID userId) {
        String key = buildKey(flightId, seatNumber);
        try {
            redisTemplate.execute(COMPARE_AND_DELETE_SCRIPT, List.of(key), userId.toString());
        } catch (RuntimeException ex) {
            log.warn("Failed to release Redis seat lock for key {}", key);
        }
    }

    private String buildKey(UUID flightId, String seatNumber) {
        return KEY_PREFIX + flightId + ":" + seatNumber;
    }
}
