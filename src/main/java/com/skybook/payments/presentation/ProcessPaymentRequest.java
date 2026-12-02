package com.skybook.payments.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ProcessPaymentRequest(
        @NotNull(message = "Reservation ID is required")
        UUID reservationId,

        @NotBlank(message = "Payment method token is required")
        String paymentMethodToken,

        boolean simulateFailure
) {
}
