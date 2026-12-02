package com.skybook.seats.presentation;

import com.skybook.seats.application.HoldSeatsUseCase.HoldResult;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record HoldSeatsResponse(
        UUID flightId,
        List<String> seatNumbers,
        Instant holdExpiresAt
) {
    public static HoldSeatsResponse from(HoldResult result) {
        return new HoldSeatsResponse(result.flightId(), result.seatNumbers(), result.expiresAt());
    }
}
