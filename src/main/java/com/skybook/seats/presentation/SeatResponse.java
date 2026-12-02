package com.skybook.seats.presentation;

import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SeatResponse(
        UUID inventoryId,
        String seatNumber,
        String cabinClass,
        int rowNumber,
        String columnLetter,
        double positionX,
        double positionY,
        double positionZ,
        BigDecimal extraFee,
        List<String> features,
        List<String> restrictions,
        String status,
        boolean heldByCurrentUser,
        Instant holdExpiresAt
) {
    public static SeatResponse from(FlightSeat seat, UUID currentUserId, Instant now) {
        SeatStatus effective = seat.effectiveStatus(now);
        boolean heldByMe = effective == SeatStatus.HELD
                && currentUserId != null
                && currentUserId.equals(seat.heldByUserId());
        return new SeatResponse(
                seat.inventoryId(),
                seat.seatNumber(),
                seat.cabinClass().name(),
                seat.rowNumber(),
                seat.columnLetter(),
                seat.positionX(),
                seat.positionY(),
                seat.positionZ(),
                seat.extraFee(),
                seat.features(),
                seat.restrictions(),
                effective.name(),
                heldByMe,
                effective == SeatStatus.HELD ? seat.holdExpiresAt() : null
        );
    }
}
