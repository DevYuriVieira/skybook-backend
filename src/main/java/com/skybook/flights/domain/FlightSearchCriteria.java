package com.skybook.flights.domain;

import com.skybook.aircraft.domain.CabinClass;
import java.math.BigDecimal;
import java.time.LocalDate;

public record FlightSearchCriteria(
        String origin,
        String destination,
        LocalDate departureDate,
        CabinClass cabinClass,
        int passengers,
        BigDecimal maxPrice,
        Integer maxDurationMinutes,
        String airlineCode,
        Integer maxStops,
        String sortBy,
        int page,
        int size
) {
}
