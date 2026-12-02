package com.skybook.shared.outbox;

import com.skybook.notifications.domain.NotificationPort;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisStreamOutboxSink implements OutboxEventSink {

    public static final String DOMAIN_STREAM_KEY = "skybook:domain-events";
    private static final Logger log = LoggerFactory.getLogger(RedisStreamOutboxSink.class);

    private final NotificationPort notificationPort;
    private final Optional<StringRedisTemplate> redisTemplate;

    public RedisStreamOutboxSink(
            NotificationPort notificationPort,
            Optional<StringRedisTemplate> redisTemplate
    ) {
        this.notificationPort = notificationPort;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void publish(OutboxEventJpaEntity event) {
        if ("RESERVATION_CONFIRMED".equals(event.getEventType())) {
            notificationPort.notifyReservationConfirmed(event.getAggregateId(), event.getPayload());
        } else if ("RESERVATION_CANCELLED".equals(event.getEventType())) {
            notificationPort.notifyReservationCancelled(event.getAggregateId(), event.getPayload());
        }

        if (redisTemplate.isEmpty()) {
            log.info("[OUTBOX_FALLBACK] eventId={} type={} aggregateId={} payload={}",
                    event.getId(), event.getEventType(), event.getAggregateId(), event.getPayload());
            return;
        }

        try {
            Map<String, String> recordFields = Map.of(
                    "eventId", String.valueOf(event.getId()),
                    "aggregateType", event.getAggregateType(),
                    "aggregateId", String.valueOf(event.getAggregateId()),
                    "eventType", event.getEventType(),
                    "payload", event.getPayload()
            );
            redisTemplate.get().opsForStream().add(StreamRecords.string(recordFields).withStreamKey(DOMAIN_STREAM_KEY));
        } catch (RuntimeException ex) {
            log.warn("Redis stream unavailable for outbox event {}; notification dispatched directly", event.getId(), ex);
        }
    }
}
