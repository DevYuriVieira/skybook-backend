package com.skybook.passengers.domain;

import java.time.LocalDate;
import java.util.UUID;

public record PassengerAssignment(
        UUID id,
        UUID seatInventoryId,
        String seatNumber,
        String cabinClass,
        String fullName,
        String documentNumber,
        LocalDate birthDate,
        String nationality,
        String email
) {
}
