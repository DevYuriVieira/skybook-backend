package com.skybook.reservations.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateReservationRequest(
        @NotNull(message = "Flight ID is required")
        UUID flightId,

        @NotEmpty(message = "At least one passenger is required")
        @Size(max = 6, message = "Maximum of 6 passengers per reservation")
        List<@Valid PassengerRequest> passengers,

        @Size(max = 3)
        String currency,

        @Size(max = 40)
        String mealPreference,

        @Size(max = 40)
        String groundPrivilege
) {
    public CreateReservationRequest(UUID flightId, List<PassengerRequest> passengers) {
        this(flightId, passengers, null, null, null);
    }

    public record PassengerRequest(
            @NotBlank(message = "Seat number is required")
            String seatNumber,

            @NotBlank(message = "Passenger full name is required")
            @Size(min = 2, max = 150)
            String fullName,

            @NotBlank(message = "Document / Passport number is required")
            @Size(min = 4, max = 50)
            String documentNumber,

            @NotNull(message = "Birth date is required")
            @Past(message = "Birth date must be in the past")
            LocalDate birthDate,

            @NotBlank(message = "Nationality is required")
            @Size(min = 2, max = 60)
            String nationality,

            @Email(message = "Passenger email must be valid")
            String email
    ) {
    }
}
