package com.skybook.seats.domain;

import com.skybook.aircraft.domain.CabinClass;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FlightSeat(
        UUID inventoryId,
        UUID flightId,
        UUID seatLayoutId,
        String seatNumber,
        CabinClass cabinClass,
        int rowNumber,
        String columnLetter,
        double positionX,
        double positionY,
        double positionZ,
        BigDecimal extraFee,
        List<String> features,
        List<String> restrictions,
        SeatStatus status,
        UUID heldByUserId,
        Instant holdExpiresAt,
        long version
) {
    public SeatStatus effectiveStatus(Instant now) {
        if (status == SeatStatus.HELD && (holdExpiresAt == null || !holdExpiresAt.isAfter(now))) {
            return SeatStatus.AVAILABLE;
        }
        return status;
    }

    public boolean canBeHeldBy(UUID userId, Instant now) {
        SeatStatus current = effectiveStatus(now);
        return current == SeatStatus.AVAILABLE
                || (current == SeatStatus.HELD && userId.equals(heldByUserId));
    }

    public boolean isActivelyHeldBy(UUID userId, Instant now) {
        return effectiveStatus(now) == SeatStatus.HELD && userId.equals(heldByUserId);
    }
}
