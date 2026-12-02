package com.skybook.shared.outbox;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);
    private static final int BATCH_SIZE = 50;
    private static final int MAX_RETRIES = 5;

    private final SpringDataOutboxRepository outboxRepository;
    private final OutboxEventSink outboxEventSink;
    private final Optional<Counter> publishedCounter;
    private final Optional<Counter> retriedCounter;
    private final Optional<Counter> deadLetterCounter;
    private final AtomicBoolean relayBusy = new AtomicBoolean(false);

    @Autowired
    public OutboxRelayScheduler(
            SpringDataOutboxRepository outboxRepository,
            OutboxEventSink outboxEventSink,
            Optional<MeterRegistry> meterRegistry
    ) {
        this.outboxRepository = outboxRepository;
        this.outboxEventSink = outboxEventSink;
        this.publishedCounter = meterRegistry.map(r -> r.counter("skybook.outbox.published"));
        this.retriedCounter = meterRegistry.map(r -> r.counter("skybook.outbox.retried"));
        this.deadLetterCounter = meterRegistry.map(r -> r.counter("skybook.outbox.dead_lettered"));
    }

    public boolean isRelayBusy() {
        return relayBusy.get();
    }

    @Scheduled(fixedDelayString = "10000")
    @Transactional
    public void publishPendingEvents() {
        if (!relayBusy.compareAndSet(false, true)) {
            return;
        }
        try {
            List<OutboxEventJpaEntity> batch = outboxRepository.claimPendingBatch(BATCH_SIZE);
            Instant now = Instant.now();
            for (OutboxEventJpaEntity event : batch) {
                try {
                    outboxEventSink.publish(event);
                    event.markPublished(now);
                    publishedCounter.ifPresent(Counter::increment);
                } catch (RuntimeException ex) {
                    event.recordFailure(MAX_RETRIES);
                    if ("FAILED".equals(event.getStatus())) {
                        deadLetterCounter.ifPresent(Counter::increment);
                        log.error("Outbox event {} ({}) moved to DEAD LETTER after {} retries",
                                event.getId(), event.getEventType(), MAX_RETRIES, ex);
                    } else {
                        retriedCounter.ifPresent(Counter::increment);
                        log.warn("Failed relaying outbox event {} ({}), attempt {}",
                                event.getId(), event.getEventType(), event.getRetryCount(), ex);
                    }
                }
            }
            if (!batch.isEmpty()) {
                outboxRepository.saveAll(batch);
            }
        } finally {
            relayBusy.set(false);
        }
    }
}
