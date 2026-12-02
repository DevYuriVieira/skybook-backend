package com.skybook.payments.presentation;

import com.skybook.payments.domain.PaymentRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID reservationId,
        String idempotencyKey,
        BigDecimal amount,
        String currency,
        String provider,
        String providerReference,
        String status,
        String failureReason,
        boolean sandboxMode,
        Instant createdAt
) {
    public static PaymentResponse from(PaymentRecord record) {
        return new PaymentResponse(
                record.id(),
                record.reservationId(),
                record.idempotencyKey(),
                record.amount(),
                record.currency(),
                record.provider(),
                record.providerReference(),
                record.status().name(),
                record.failureReason(),
                "SKYBOOK_SANDBOX".equals(record.provider()),
                record.createdAt()
        );
    }
}
