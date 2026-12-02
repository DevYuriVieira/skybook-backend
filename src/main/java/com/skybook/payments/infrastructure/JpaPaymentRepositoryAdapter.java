package com.skybook.payments.infrastructure;

import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentRepositoryPort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaPaymentRepositoryAdapter implements PaymentRepositoryPort {

    private final SpringDataPaymentRepository repository;

    public JpaPaymentRepositoryAdapter(SpringDataPaymentRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey) {
        return repository.findByIdempotencyKey(idempotencyKey).map(PaymentJpaEntity::toDomain);
    }

    @Override
    public Optional<PaymentRecord> findLatestByReservationId(UUID reservationId) {
        return repository.findFirstByReservationIdOrderByCreatedAtDesc(reservationId).map(PaymentJpaEntity::toDomain);
    }

    @Override
    public PaymentRecord save(PaymentRecord payment) {
        return repository.save(PaymentJpaEntity.fromDomain(payment)).toDomain();
    }
}
