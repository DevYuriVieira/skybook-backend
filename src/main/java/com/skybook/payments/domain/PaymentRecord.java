package com.skybook.payments.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentRecord(
        UUID id,
        UUID reservationId,
        String idempotencyKey,
        BigDecimal amount,
        String currency,
        String provider,
        String providerReference,
        PaymentStatus status,
        String failureReason,
        Instant createdAt,
        Instant updatedAt
) {
}
