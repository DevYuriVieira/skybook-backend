package com.skybook.seats.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class SeatEventBroadcasterTest {

    @Test
    void registersSubscribersAndBroadcastsSeatChangesLocallyWhenRedisAbsent() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        SeatEventBroadcaster broadcaster = new SeatEventBroadcaster(Optional.empty(), Optional.of(meterRegistry));
        UUID flightId = UUID.randomUUID();

        SseEmitter emitter = broadcaster.subscribe(flightId);
        assertThat(emitter).isNotNull();
        assertThat(broadcaster.subscriberCount(flightId)).isEqualTo(1);
        assertThat(meterRegistry.get("skybook.sse.active_subscribers").gauge().value()).isEqualTo(1.0);

        broadcaster.publishSeatChange(flightId, "HELD", List.of("12A", "12B"));
        assertThat(broadcaster.subscriberCount(flightId)).isEqualTo(1);

        emitter.complete();
        broadcaster.publishSeatChange(flightId, "RELEASED", List.of("12A"));
    }

    @Test
    void publishesViaRedisMeshAndFallsBackWhenRedisThrows() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        SeatEventBroadcaster broadcaster = new SeatEventBroadcaster(Optional.of(redisTemplate), Optional.empty());
        UUID flightId = UUID.randomUUID();
        broadcaster.subscribe(flightId);

        broadcaster.publishSeatChange(flightId, "BOOKED", List.of("12A"));
        verify(redisTemplate).convertAndSend(eq(SeatEventBroadcaster.SEAT_EVENTS_CHANNEL), anyString());

        doThrow(new RuntimeException("Redis down"))
                .when(redisTemplate).convertAndSend(eq(SeatEventBroadcaster.SEAT_EVENTS_CHANNEL), anyString());
        broadcaster.publishSeatChange(flightId, "RELEASED", List.of("12A"));

        String encoded = SeatEventBroadcaster.encodeEvent(
                new SeatEventBroadcaster.SeatChangeEvent(flightId, "HELD", List.of("4A"), java.time.Instant.now())
        );
        broadcaster.handleMeshMessage(encoded);
        assertThat(broadcaster.subscriberCount(flightId)).isEqualTo(1);
    }

    @Test
    void skipsDispatchWhenSeatListIsEmpty() {
        SeatEventBroadcaster broadcaster = new SeatEventBroadcaster();
        UUID flightId = UUID.randomUUID();
        broadcaster.subscribe(flightId);

        broadcaster.publishSeatChange(flightId, "HELD", List.of());
        assertThat(broadcaster.subscriberCount(flightId)).isEqualTo(1);
    }
}
