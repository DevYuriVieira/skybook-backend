package com.skybook.payments.infrastructure;

import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payments")
public class PaymentJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "reservation_id", nullable = false)
    private UUID reservationId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(name = "provider_reference", length = 120)
    private String providerReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private PaymentStatus status;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentJpaEntity() {
    }

    public static PaymentJpaEntity fromDomain(PaymentRecord record) {
        PaymentJpaEntity entity = new PaymentJpaEntity();
        entity.id = record.id();
        entity.reservationId = record.reservationId();
        entity.idempotencyKey = record.idempotencyKey();
        entity.amount = record.amount();
        entity.currency = record.currency();
        entity.provider = record.provider();
        entity.providerReference = record.providerReference();
        entity.status = record.status();
        entity.failureReason = record.failureReason();
        entity.createdAt = record.createdAt();
        entity.updatedAt = record.updatedAt();
        return entity;
    }

    public PaymentRecord toDomain() {
        return new PaymentRecord(
                id,
                reservationId,
                idempotencyKey,
                amount,
                currency,
                provider,
                providerReference,
                status,
                failureReason,
                createdAt,
                updatedAt
        );
    }
}
