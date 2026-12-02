package com.skybook.shared.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxRelaySchedulerTest {

    @Test
    void publishesPendingEventsAndMarksThemPublished() {
        SpringDataOutboxRepository repo = mock(SpringDataOutboxRepository.class);
        OutboxEventSink sink = mock(OutboxEventSink.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        OutboxEventJpaEntity event = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CONFIRMED", "SB9K2A", Instant.now()
        );
        when(repo.claimPendingBatch(50)).thenReturn(List.of(event));

        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, sink, Optional.of(meterRegistry));
        scheduler.publishPendingEvents();

        verify(sink).publish(event);
        verify(repo).saveAll(List.of(event));
        assertThat(event.getStatus()).isEqualTo("PUBLISHED");
        assertThat(meterRegistry.get("skybook.outbox.published").counter().count()).isEqualTo(1.0);
    }

    @Test
    void movesFailedEventsToDeadLetterAfterMaxRetries() {
        SpringDataOutboxRepository repo = mock(SpringDataOutboxRepository.class);
        OutboxEventSink sink = mock(OutboxEventSink.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        OutboxEventJpaEntity event = OutboxEventJpaEntity.pending(
                "RESERVATION", UUID.randomUUID(), "RESERVATION_CONFIRMED", "FAIL99", Instant.now()
        );
        for (int i = 0; i < 4; i += 1) {
            event.recordFailure(5);
        }
        when(repo.claimPendingBatch(50)).thenReturn(List.of(event));
        doThrow(new RuntimeException("Broker timeout")).when(sink).publish(event);

        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, sink, Optional.of(meterRegistry));
        scheduler.publishPendingEvents();

        assertThat(event.getStatus()).isEqualTo("FAILED");
        assertThat(event.getRetryCount()).isEqualTo(5);
        assertThat(meterRegistry.get("skybook.outbox.dead_lettered").counter().count()).isEqualTo(1.0);
    }
}
