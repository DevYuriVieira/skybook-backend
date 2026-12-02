package com.skybook.aircraft.domain;

import java.util.UUID;

public record Aircraft(
        UUID id,
        String model,
        String manufacturer,
        int totalSeats,
        boolean hasResidenceSuite
) {
}
