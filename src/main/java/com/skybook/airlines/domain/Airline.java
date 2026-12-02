package com.skybook.airlines.domain;

import java.util.UUID;

public record Airline(
        UUID id,
        String code,
        String name,
        String country
) {
}
