package com.skybook.shared.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ReservationConfirmedEventData(
        UUID reservationId,
        String bookingCode,
        UUID flightId,
        String currency,
        BigDecimal totalAmount,
        Instant confirmedAt
) {
    public ReservationConfirmedEventData {
        Objects.requireNonNull(reservationId, "reservationId must not be null");
        Objects.requireNonNull(bookingCode, "bookingCode must not be null");
        Objects.requireNonNull(flightId, "flightId must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(totalAmount, "totalAmount must not be null");
        Objects.requireNonNull(confirmedAt, "confirmedAt must not be null");
        if (bookingCode.isBlank()) {
            throw new IllegalArgumentException("bookingCode must not be blank");
        }
        if (currency.isBlank()) {
            throw new IllegalArgumentException("currency must not be blank");
        }
        if (totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("totalAmount must be positive");
        }
    }
}
