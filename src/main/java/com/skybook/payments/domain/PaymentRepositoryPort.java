package com.skybook.payments.domain;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepositoryPort {

    Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentRecord> findLatestByReservationId(UUID reservationId);

    PaymentRecord save(PaymentRecord payment);
}
