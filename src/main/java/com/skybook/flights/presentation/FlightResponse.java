package com.skybook.flights.presentation;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.flights.domain.FlightInfo;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FlightResponse(
        UUID id,
        String flightNumber,
        String airlineCode,
        String airlineName,
        String aircraftModel,
        boolean hasResidenceSuite,
        String originCode,
        String originCity,
        String destinationCode,
        String destinationCity,
        Instant departureUtc,
        Instant arrivalUtc,
        int durationMinutes,
        int stops,
        BigDecimal basePrice,
        BigDecimal cabinPrice,
        String cabinClass,
        String currency,
        String status,
        String gate,
        long availableSeats
) {
    public static FlightResponse from(FlightInfo f, CabinClass cabin) {
        CabinClass resolvedCabin = cabin == null ? CabinClass.ECONOMY : cabin;
        return new FlightResponse(
                f.id(),
                f.flightNumber(),
                f.airline().code(),
                f.airline().name(),
                f.aircraft().model(),
                f.aircraft().hasResidenceSuite(),
                f.origin().code(),
                f.origin().city(),
                f.destination().code(),
                f.destination().city(),
                f.departureUtc(),
                f.arrivalUtc(),
                f.durationMinutes(),
                f.stops(),
                f.basePrice(),
                f.priceForCabin(resolvedCabin),
                resolvedCabin.name(),
                f.currency(),
                f.status().name(),
                f.gate(),
                f.availableSeats()
        );
    }
}
