package com.skybook.airports.domain;

public record Airport(
        String code,
        String name,
        String city,
        String country,
        String timezone
) {
}
