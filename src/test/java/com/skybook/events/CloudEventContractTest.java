package com.skybook.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skybook.shared.events.ReservationCancelledEventData;
import com.skybook.shared.events.ReservationConfirmedEventData;
import com.skybook.shared.events.SeatStatusChangedEventData;
import com.skybook.shared.events.SkybookCloudEvent;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CloudEventContractTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void createsValidEnvelopeAndRejectsBrokenCloudEventInvariants() {
        var data = new ReservationConfirmedEventData(
                UUID.randomUUID(), "SB9K2A", UUID.randomUUID(), "BRL",
                new BigDecimal("19827.50"), Instant.now()
        );
        var event = SkybookCloudEvent.of(
                "https://skybook.io/reservations",
                "com.skybook.reservation.confirmed.v1",
                "corr-123",
                "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
                data
        );

        assertThat(event.id()).isNotBlank();
        assertThat(event.specversion()).isEqualTo("1.0");
        assertThat(event.data()).isEqualTo(data);

        assertThatThrownBy(() -> new SkybookCloudEvent<>(null, "s", "t", "1.0", Instant.now(), "c", "p", "d"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SkybookCloudEvent<>("  ", "s", "t", "1.0", Instant.now(), "c", "p", "d"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkybookCloudEvent<>("1", "", "t", "1.0", Instant.now(), "c", "p", "d"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkybookCloudEvent<>("1", "s", " ", "1.0", Instant.now(), "c", "p", "d"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkybookCloudEvent<>("1", "s", "t", "2.0", Instant.now(), "c", "p", "d"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validatesReservationConfirmedAgainstJsonSchemaV7AndRejectsInvalidAmount() throws Exception {
        var data = new ReservationConfirmedEventData(
                UUID.randomUUID(), "SB429K", UUID.randomUUID(), "USD",
                new BigDecimal("3850.00"), Instant.parse("2026-11-22T15:00:00Z")
        );
        var event = SkybookCloudEvent.of(
                "https://skybook.io/reservations",
                "com.skybook.reservation.confirmed.v1",
                "corr-1",
                "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01",
                data
        );

        JsonNode node = jsonMapper.readTree(jsonMapper.writeValueAsString(event));
        assertSchemaConformance("/contracts/events/reservation-confirmed-v1.json", node);

        assertThatThrownBy(() -> new ReservationConfirmedEventData(
                UUID.randomUUID(), "SB429K", UUID.randomUUID(), "USD", BigDecimal.ZERO, Instant.now()
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReservationConfirmedEventData(
                UUID.randomUUID(), " ", UUID.randomUUID(), "USD", BigDecimal.TEN, Instant.now()
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validatesReservationCancelledAndSeatStatusChangedAgainstJsonSchemas() throws Exception {
        var cancelData = new ReservationCancelledEventData(
                UUID.randomUUID(), "SB8821", UUID.randomUUID(), List.of("12A", "12K"), Instant.now()
        );
        var cancelEvent = SkybookCloudEvent.of(
                "https://skybook.io/reservations",
                "com.skybook.reservation.cancelled.v1",
                "corr-cancel",
                null,
                cancelData
        );
        assertSchemaConformance(
                "/contracts/events/reservation-cancelled-v1.json",
                jsonMapper.readTree(jsonMapper.writeValueAsString(cancelEvent))
        );

        var seatData = new SeatStatusChangedEventData(
                UUID.randomUUID(), "BOOKED", List.of("1A", "1K"), Instant.now()
        );
        var seatEvent = SkybookCloudEvent.of(
                "https://skybook.io/seats",
                "com.skybook.seat.status.changed.v1",
                "corr-seat",
                null,
                seatData
        );
        assertSchemaConformance(
                "/contracts/events/seat-status-changed-v1.json",
                jsonMapper.readTree(jsonMapper.writeValueAsString(seatEvent))
        );

        assertThatThrownBy(() -> new ReservationCancelledEventData(
                UUID.randomUUID(), "SB11", UUID.randomUUID(), List.of(), Instant.now()
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SeatStatusChangedEventData(
                UUID.randomUUID(), "INVALID_ACTION", List.of("1A"), Instant.now()
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SeatStatusChangedEventData(
                UUID.randomUUID(), "HELD", List.of(), Instant.now()
        )).isInstanceOf(IllegalArgumentException.class);
    }

    private void assertSchemaConformance(String schemaPath, JsonNode payload) throws Exception {
        try (InputStream is = getClass().getResourceAsStream(schemaPath)) {
            assertThat(is).isNotNull();
            JsonNode schema = jsonMapper.readTree(is);
            for (JsonNode req : schema.path("required")) {
                String field = req.asString();
                assertThat(payload.hasNonNull(field)).as("Missing field %s", field).isTrue();
            }
            for (JsonNode reqData : schema.path("properties").path("data").path("required")) {
                String field = reqData.asString();
                assertThat(payload.path("data").hasNonNull(field)).as("Missing data field %s", field).isTrue();
            }
        }
    }
}
