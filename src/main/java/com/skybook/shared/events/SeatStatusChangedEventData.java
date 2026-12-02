package com.skybook.shared.events;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record SeatStatusChangedEventData(
        UUID flightId,
        String action,
        List<String> seatNumbers,
        Instant occurredAt
) {
    private static final Set<String> ALLOWED_ACTIONS = Set.of("HELD", "BOOKED", "RELEASED");

    public SeatStatusChangedEventData {
        Objects.requireNonNull(flightId, "flightId must not be null");
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(seatNumbers, "seatNumbers must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        if (!ALLOWED_ACTIONS.contains(action)) {
            throw new IllegalArgumentException("Unsupported seat status action: " + action);
        }
        if (seatNumbers.isEmpty()) {
            throw new IllegalArgumentException("seatNumbers must not be empty");
        }
        seatNumbers = List.copyOf(seatNumbers);
    }
}
