package com.skybook.resilience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.currency.application.FxRateService;
import com.skybook.currency.infrastructure.SpringDataFxRateRepository;
import com.skybook.notifications.domain.NotificationPort;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.shared.outbox.OutboxEventJpaEntity;
import com.skybook.shared.outbox.OutboxEventSink;
import com.skybook.shared.outbox.OutboxRelayScheduler;
import com.skybook.shared.outbox.RedisStreamOutboxSink;
import com.skybook.shared.outbox.SpringDataOutboxRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class FailureInjectionAndResilienceTest {

    @Test
    void outboxBulkheadPreventsOverlappingExecutionAndResetsFlagAfterCompletion() throws Exception {
        SpringDataOutboxRepository repo = mock(SpringDataOutboxRepository.class);
        OutboxEventSink sink = mock(OutboxEventSink.class);
        OutboxEventJpaEntity event = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CONFIRMED", "SB-LOCK", Instant.now()
        );
        when(repo.claimPendingBatch(50)).thenReturn(List.of(event));

        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(inv -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            return null;
        }).when(sink).publish(event);

        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, sink, Optional.empty());
        assertThat(scheduler.isRelayBusy()).isFalse();

        try (var pool = Executors.newSingleThreadExecutor()) {
            Future<?> running = pool.submit(scheduler::publishPendingEvents);
            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(scheduler.isRelayBusy()).isTrue();

            scheduler.publishPendingEvents();

            release.countDown();
            running.get(2, TimeUnit.SECONDS);
        }

        assertThat(scheduler.isRelayBusy()).isFalse();
        verify(repo, times(1)).claimPendingBatch(50);
    }

    @Test
    void outboxRelayIsolatesFailedEventAndAdvancesHealthySiblingWithAccurateMetrics() {
        SpringDataOutboxRepository repo = mock(SpringDataOutboxRepository.class);
        OutboxEventSink sink = mock(OutboxEventSink.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        OutboxEventJpaEntity healthy = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CONFIRMED", "SB-OK", Instant.now()
        );
        OutboxEventJpaEntity failing = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CANCELLED", "SB-ERR", Instant.now()
        );
        when(repo.claimPendingBatch(50)).thenReturn(List.of(failing, healthy));
        doThrow(new RuntimeException("Transient broker glitch")).when(sink).publish(failing);

        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, sink, Optional.of(registry));
        scheduler.publishPendingEvents();

        assertThat(failing.getStatus()).isEqualTo("PENDING");
        assertThat(failing.getRetryCount()).isEqualTo(1);
        assertThat(healthy.getStatus()).isEqualTo("PUBLISHED");
        assertThat(registry.get("skybook.outbox.retried").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("skybook.outbox.published").counter().count()).isEqualTo(1.0);
    }

    @SuppressWarnings("unchecked")
    @Test
    void redisStreamSinkDegradesGracefullyWhenRedisStreamAppendFails() {
        NotificationPort notificationPort = mock(NotificationPort.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        StreamOperations<String, Object, Object> streamOps = mock(StreamOperations.class);
        when(redisTemplate.opsForStream()).thenReturn(streamOps);
        when(streamOps.add(any())).thenThrow(new RuntimeException("Redis XADD failure"));

        RedisStreamOutboxSink sink = new RedisStreamOutboxSink(notificationPort, Optional.of(redisTemplate));
        UUID resId = UUID.randomUUID();
        OutboxEventJpaEntity event = OutboxEventJpaEntity.pending(
                "RESERVATION", resId, "RESERVATION_CONFIRMED", "SB-STREAM", Instant.now()
        );

        assertThatCode(() -> sink.publish(event)).doesNotThrowAnyException();
        verify(notificationPort).notifyReservationConfirmed(resId, "SB-STREAM");
    }

    @Test
    void seatBroadcasterFallsBackLocallyOnRedisOutageAndIgnoresCorruptMeshPayloads() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        doThrow(new RuntimeException("Pub/Sub unreachable"))
                .when(redisTemplate).convertAndSend(anyString(), anyString());

        SeatEventBroadcaster broadcaster = new SeatEventBroadcaster(Optional.of(redisTemplate), Optional.empty());
        UUID flightId = UUID.randomUUID();
        broadcaster.subscribe(flightId);

        assertThatCode(() -> broadcaster.publishSeatChange(flightId, "BOOKED", List.of("4A"))).doesNotThrowAnyException();
        assertThatCode(() -> broadcaster.handleMeshMessage("not-valid-mesh-data")).doesNotThrowAnyException();
        assertThatCode(() -> broadcaster.handleMeshMessage(null)).doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    @Test
    void fxServiceSurvivesSimultaneousRedisAndPostgresOutagesViaInMemoryFallback() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("Redis connection refused"));

        SpringDataFxRateRepository repo = mock(SpringDataFxRateRepository.class);
        when(repo.findAll()).thenThrow(new RuntimeException("PostgreSQL connection timeout"));

        FxRateService service = new FxRateService(repo, Optional.of(redisTemplate));
        Map<String, BigDecimal> rates = service.getRatesFromUsd();

        assertThat(rates)
                .containsEntry("USD", new BigDecimal("1.000000"))
                .containsEntry("BRL", new BigDecimal("5.150000"))
                .containsEntry("EUR", new BigDecimal("0.920000"))
                .containsEntry("GBP", new BigDecimal("0.790000"));
    }
}
