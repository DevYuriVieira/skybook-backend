package com.skybook.seats.application;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class SeatEventBroadcaster {

    public static final String SEAT_EVENTS_CHANNEL = "skybook:seat-events";

    private static final Logger log = LoggerFactory.getLogger(SeatEventBroadcaster.class);
    private static final long EMITTER_TIMEOUT_MS = 300_000L;

    private final Map<UUID, CopyOnWriteArrayList<SseEmitter>> subscribers = new ConcurrentHashMap<>();
    private final Optional<StringRedisTemplate> redisTemplate;

    public SeatEventBroadcaster() {
        this(Optional.empty(), Optional.empty());
    }

    @Autowired
    public SeatEventBroadcaster(
            Optional<StringRedisTemplate> redisTemplate,
            Optional<MeterRegistry> meterRegistry
    ) {
        this.redisTemplate = redisTemplate;
        meterRegistry.ifPresent(reg -> Gauge.builder("skybook.sse.active_subscribers", this, SeatEventBroadcaster::totalSubscriberCount)
                .description("Active SSE subscribers streaming real-time seat updates")
                .register(reg));
    }

    public SseEmitter subscribe(UUID flightId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> list = subscribers.computeIfAbsent(flightId, id -> new CopyOnWriteArrayList<>());
        list.add(emitter);

        Runnable cleanup = () -> removeEmitter(flightId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(new SeatStreamStatus(flightId, Instant.now())));
        } catch (IOException ex) {
            removeEmitter(flightId, emitter);
        }

        return emitter;
    }

    public void publishSeatChange(UUID flightId, String action, List<String> seatNumbers) {
        if (seatNumbers == null || seatNumbers.isEmpty()) {
            return;
        }
        SeatChangeEvent payload = new SeatChangeEvent(flightId, action, List.copyOf(seatNumbers), Instant.now());
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch(flightId, payload);
                }
            });
            return;
        }
        dispatch(flightId, payload);
    }

    public void handleMeshMessage(String encodedMessage) {
        SeatChangeEvent event = decodeEvent(encodedMessage);
        if (event != null) {
            deliverLocally(event.flightId(), event);
        }
    }

    int subscriberCount(UUID flightId) {
        CopyOnWriteArrayList<SseEmitter> list = subscribers.get(flightId);
        return list == null ? 0 : list.size();
    }

    int totalSubscriberCount() {
        return subscribers.values().stream().mapToInt(CopyOnWriteArrayList::size).sum();
    }

    private void dispatch(UUID flightId, SeatChangeEvent payload) {
        if (redisTemplate.isPresent()) {
            try {
                redisTemplate.get().convertAndSend(SEAT_EVENTS_CHANNEL, encodeEvent(payload));
                return;
            } catch (RuntimeException ex) {
                log.warn("Redis Pub/Sub seat broadcast unavailable, delivering locally", ex);
            }
        }
        deliverLocally(flightId, payload);
    }

    void deliverLocally(UUID flightId, SeatChangeEvent payload) {
        CopyOnWriteArrayList<SseEmitter> list = subscribers.get(flightId);
        if (list == null || list.isEmpty()) {
            return;
        }
        List<SseEmitter> stale = new ArrayList<>();
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event()
                        .name("seat-update")
                        .data(payload));
            } catch (Exception ex) {
                stale.add(emitter);
            }
        }
        if (!stale.isEmpty()) {
            list.removeAll(stale);
            if (list.isEmpty()) {
                subscribers.remove(flightId, list);
            }
        }
    }

    static String encodeEvent(SeatChangeEvent payload) {
        return String.join("|",
                payload.flightId().toString(),
                payload.action(),
                String.join(",", payload.seatNumbers()),
                payload.occurredAt().toString());
    }

    static SeatChangeEvent decodeEvent(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] parts = raw.split("\\|", 4);
        if (parts.length != 4) {
            return null;
        }
        try {
            UUID flightId = UUID.fromString(parts[0]);
            String action = parts[1];
            List<String> seats = Arrays.stream(parts[2].split(","))
                    .filter(s -> !s.isBlank())
                    .toList();
            Instant occurredAt = Instant.parse(parts[3]);
            return new SeatChangeEvent(flightId, action, seats, occurredAt);
        } catch (RuntimeException ex) {
            log.debug("Ignoring malformed seat mesh payload: {}", raw);
            return null;
        }
    }

    private void removeEmitter(UUID flightId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = subscribers.get(flightId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                subscribers.remove(flightId, list);
            }
        }
    }

    public record SeatStreamStatus(UUID flightId, Instant connectedAt) {
    }

    public record SeatChangeEvent(UUID flightId, String action, List<String> seatNumbers, Instant occurredAt) {
    }
}
