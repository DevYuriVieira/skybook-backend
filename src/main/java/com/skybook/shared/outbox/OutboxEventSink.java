package com.skybook.shared.outbox;

public interface OutboxEventSink {

    void publish(OutboxEventJpaEntity event);
}
