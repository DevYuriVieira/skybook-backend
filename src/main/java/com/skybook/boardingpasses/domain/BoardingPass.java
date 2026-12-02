package com.skybook.boardingpasses.domain;

import java.time.Instant;
import java.util.UUID;

public record BoardingPass(
        UUID id,
        UUID reservationId,
        UUID reservationPassengerId,
        String passCode,
        String bookingCode,
        String passengerName,
        String flightNumber,
        String originCode,
        String destinationCode,
        Instant departureUtc,
        String seatNumber,
        String cabinClass,
        String gate,
        String boardingGroup,
        String qrPayload,
        Instant issuedAt
) {
}
