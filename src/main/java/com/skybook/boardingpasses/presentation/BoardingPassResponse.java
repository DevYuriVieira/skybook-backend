package com.skybook.boardingpasses.presentation;

import com.skybook.boardingpasses.domain.BoardingPass;
import java.time.Instant;
import java.util.UUID;

public record BoardingPassResponse(
        UUID id,
        UUID reservationId,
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
    public static BoardingPassResponse from(BoardingPass bp) {
        return new BoardingPassResponse(
                bp.id(),
                bp.reservationId(),
                bp.passCode(),
                bp.bookingCode(),
                bp.passengerName(),
                bp.flightNumber(),
                bp.originCode(),
                bp.destinationCode(),
                bp.departureUtc(),
                bp.seatNumber(),
                bp.cabinClass(),
                bp.gate(),
                bp.boardingGroup(),
                bp.qrPayload(),
                bp.issuedAt()
        );
    }
}
