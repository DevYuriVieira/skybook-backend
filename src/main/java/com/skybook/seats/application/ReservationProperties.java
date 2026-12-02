package com.skybook.seats.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "skybook.reservation")
public record ReservationProperties(
        long seatHoldTtlSeconds
) {
}
