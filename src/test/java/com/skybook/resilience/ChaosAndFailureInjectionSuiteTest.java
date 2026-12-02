package com.skybook.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.infrastructure.RedisSeatLockAdapter;
import com.skybook.shared.outbox.OutboxEventJpaEntity;
import com.skybook.shared.outbox.OutboxEventSink;
import com.skybook.shared.outbox.OutboxRelayScheduler;
import com.skybook.shared.outbox.SpringDataOutboxRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class ChaosAndFailureInjectionSuiteTest {

    @Test
    @SuppressWarnings("unchecked")
    void seatLockAdapterDegradesGracefullyWhenRedisThrowsOnAcquireAndRelease() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RedisSeatLockAdapter adapter = new RedisSeatLockAdapter(redis, Optional.of(registry));
        UUID flightId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(redis.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(null);
        assertThat(adapter.tryAcquire(flightId, "1A", userId, Duration.ofMinutes(5))).isFalse();

        when(redis.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenThrow(new IllegalStateException("Redis cluster unreachable"));
        assertThat(adapter.tryAcquire(flightId, "1A", userId, Duration.ofMinutes(5))).isTrue();
        assertThat(registry.get("skybook.seat_lock.redis_fallback").counter().count()).isEqualTo(1.0);

        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new IllegalStateException("Redis release timeout"));
        assertThatCode(() -> adapter.release(flightId, "1A", userId)).doesNotThrowAnyException();
    }

    @Test
    void multiWorkerOutboxRelayHandlesMixedRetryAndDeadLetterBatchWithoutDroppingHealthyEvents() {
        SpringDataOutboxRepository repo = mock(SpringDataOutboxRepository.class);
        OutboxEventSink sink = mock(OutboxEventSink.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        OutboxEventJpaEntity healthy = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CONFIRMED", "OK1", Instant.now());
        OutboxEventJpaEntity retriable = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CONFIRMED", "RETRY1", Instant.now());
        OutboxEventJpaEntity nearMax = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CANCELLED", "DEAD1", Instant.now());
        for (int i = 0; i < 4; i += 1) {
            nearMax.recordFailure(5);
        }

        when(repo.claimPendingBatch(50)).thenReturn(List.of(retriable, nearMax, healthy));
        doThrow(new RuntimeException("transient")).when(sink).publish(retriable);
        doThrow(new RuntimeException("fatal")).when(sink).publish(nearMax);

        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, sink, Optional.of(registry));
        scheduler.publishPendingEvents();

        assertThat(healthy.getStatus()).isEqualTo("PUBLISHED");
        assertThat(retriable.getStatus()).isEqualTo("PENDING");
        assertThat(retriable.getRetryCount()).isEqualTo(1);
        assertThat(nearMax.getStatus()).isEqualTo("FAILED");
        assertThat(nearMax.getRetryCount()).isEqualTo(5);
        verify(repo).saveAll(List.of(retriable, nearMax, healthy));
    }

    @Test
    void outboxSchedulerAndSseBroadcasterSurviveConcurrentTicksAndMalformedMeshMessages() throws Exception {
        SpringDataOutboxRepository repo = mock(SpringDataOutboxRepository.class);
        OutboxEventSink sink = mock(OutboxEventSink.class);
        when(repo.claimPendingBatch(50)).thenReturn(List.of());
        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, sink, Optional.empty());

        CountDownLatch gate = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> f1 = pool.submit(() -> { gate.await(); scheduler.publishPendingEvents(); return null; });
            Future<?> f2 = pool.submit(() -> { gate.await(); scheduler.publishPendingEvents(); return null; });
            gate.countDown();
            f1.get();
            f2.get();
        }
        verify(repo, atLeastOnce()).claimPendingBatch(50);
        assertThat(scheduler.isRelayBusy()).isFalse();

        SeatEventBroadcaster broadcaster = new SeatEventBroadcaster();
        assertThatCode(() -> broadcaster.handleMeshMessage(null)).doesNotThrowAnyException();
        assertThatCode(() -> broadcaster.handleMeshMessage("not-valid-mesh-payload")).doesNotThrowAnyException();
        assertThatCode(() -> broadcaster.publishSeatChange(UUID.randomUUID(), "HELD", List.of())).doesNotThrowAnyException();
    }
}
