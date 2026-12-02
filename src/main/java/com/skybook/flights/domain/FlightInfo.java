package com.skybook.flights.domain;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

public record FlightInfo(
        UUID id,
        String flightNumber,
        Airline airline,
        Aircraft aircraft,
        Airport origin,
        Airport destination,
        Instant departureUtc,
        Instant arrivalUtc,
        int durationMinutes,
        int stops,
        BigDecimal basePrice,
        String currency,
        FlightStatus status,
        String gate,
        long availableSeats
) {
    public BigDecimal priceForCabin(CabinClass cabinClass) {
        return basePrice.multiply(cabinClass.fareMultiplier()).setScale(2, RoundingMode.HALF_UP);
    }
}
