package com.skybook.shared.events;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ReservationCancelledEventData(
        UUID reservationId,
        String bookingCode,
        UUID flightId,
        List<String> releasedSeats,
        Instant cancelledAt
) {
    public ReservationCancelledEventData {
        Objects.requireNonNull(reservationId, "reservationId must not be null");
        Objects.requireNonNull(bookingCode, "bookingCode must not be null");
        Objects.requireNonNull(flightId, "flightId must not be null");
        Objects.requireNonNull(releasedSeats, "releasedSeats must not be null");
        Objects.requireNonNull(cancelledAt, "cancelledAt must not be null");
        if (bookingCode.isBlank()) {
            throw new IllegalArgumentException("bookingCode must not be blank");
        }
        if (releasedSeats.isEmpty()) {
            throw new IllegalArgumentException("releasedSeats must not be empty");
        }
        releasedSeats = List.copyOf(releasedSeats);
    }
}
