package com.skybook.reservations.domain;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.passengers.domain.PassengerAssignment;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record Reservation(
        UUID id,
        String bookingCode,
        UUID userId,
        UUID flightId,
        CabinClass cabinClass,
        ReservationStatus status,
        BigDecimal totalAmount,
        String currency,
        String mealPreference,
        String groundPrivilege,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt,
        List<PassengerAssignment> passengers
) {
    public Reservation(
            UUID id,
            String bookingCode,
            UUID userId,
            UUID flightId,
            CabinClass cabinClass,
            ReservationStatus status,
            BigDecimal totalAmount,
            String currency,
            Instant expiresAt,
            Instant createdAt,
            Instant updatedAt,
            List<PassengerAssignment> passengers
    ) {
        this(
                id,
                bookingCode,
                userId,
                flightId,
                cabinClass,
                status,
                totalAmount,
                currency,
                "SEASONAL_TASTING",
                "LOUNGE_ACCESS",
                expiresAt,
                createdAt,
                updatedAt,
                passengers
        );
    }

    public boolean isExpiredAt(Instant now) {
        return status == ReservationStatus.AWAITING_PAYMENT
                && expiresAt != null
                && !expiresAt.isAfter(now);
    }

    public boolean canBeCancelled() {
        return status == ReservationStatus.AWAITING_PAYMENT || status == ReservationStatus.CONFIRMED;
    }
}
