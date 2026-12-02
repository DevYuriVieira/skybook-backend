package com.skybook.shared.outbox;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class OutboxEventPublisher {

    private final SpringDataOutboxRepository outboxRepository;

    public OutboxEventPublisher(SpringDataOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    public void enqueue(String aggregateType, UUID aggregateId, String eventType, String payload) {
        outboxRepository.save(OutboxEventJpaEntity.pending(
                aggregateType, aggregateId, eventType, payload, Instant.now()
        ));
    }
}
