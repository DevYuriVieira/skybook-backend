package com.skybook.reservations.presentation;

import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.shared.security.PiiCryptoConverter;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReservationResponse(
        UUID id,
        String bookingCode,
        UUID flightId,
        String cabinClass,
        String status,
        BigDecimal totalAmount,
        String currency,
        String mealPreference,
        String groundPrivilege,
        Instant expiresAt,
        Instant createdAt,
        List<PassengerResponse> passengers
) {
    public static ReservationResponse from(Reservation r) {
        return new ReservationResponse(
                r.id(),
                r.bookingCode(),
                r.flightId(),
                r.cabinClass().name(),
                r.status().name(),
                r.totalAmount(),
                r.currency(),
                r.mealPreference(),
                r.groundPrivilege(),
                r.expiresAt(),
                r.createdAt(),
                r.passengers().stream().map(PassengerResponse::from).toList()
        );
    }

    public record PassengerResponse(
            UUID id,
            String seatNumber,
            String cabinClass,
            String fullName,
            String documentNumber,
            LocalDate birthDate,
            String nationality,
            String email
    ) {
        public static PassengerResponse from(PassengerAssignment p) {
            return new PassengerResponse(
                    p.id(),
                    p.seatNumber(),
                    p.cabinClass(),
                    p.fullName(),
                    PiiCryptoConverter.maskDocumentNumber(p.documentNumber()),
                    p.birthDate(),
                    p.nationality(),
                    p.email()
            );
        }
    }
}
