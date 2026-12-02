package com.skybook.seats.presentation;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record HoldSeatsRequest(
        @NotEmpty(message = "At least one seat number is required")
        @Size(max = 6, message = "You can hold at most 6 seats per request")
        List<String> seatNumbers
) {
}
