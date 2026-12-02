package com.skybook.reservations.infrastructure;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "reservations")
public class ReservationJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_code", nullable = false, unique = true, length = 12)
    private String bookingCode;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "flight_id", nullable = false)
    private UUID flightId;

    @Enumerated(EnumType.STRING)
    @Column(name = "cabin_class", nullable = false, length = 25)
    private CabinClass cabinClass;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReservationStatus status;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "meal_preference", nullable = false, length = 40)
    private String mealPreference = "SEASONAL_TASTING";

    @Column(name = "ground_privilege", nullable = false, length = 40)
    private String groundPrivilege = "LOUNGE_ACCESS";

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<ReservationPassengerJpaEntity> passengers = new ArrayList<>();

    protected ReservationJpaEntity() {
    }

    public static ReservationJpaEntity create(Reservation r) {
        ReservationJpaEntity entity = new ReservationJpaEntity();
        entity.id = r.id();
        entity.bookingCode = r.bookingCode();
        entity.userId = r.userId();
        entity.flightId = r.flightId();
        entity.cabinClass = r.cabinClass();
        entity.status = r.status();
        entity.totalAmount = r.totalAmount();
        entity.currency = r.currency();
        entity.mealPreference = r.mealPreference() == null ? "SEASONAL_TASTING" : r.mealPreference();
        entity.groundPrivilege = r.groundPrivilege() == null ? "LOUNGE_ACCESS" : r.groundPrivilege();
        entity.expiresAt = r.expiresAt();
        entity.createdAt = r.createdAt();
        entity.updatedAt = r.updatedAt();
        return entity;
    }

    public void addPassenger(ReservationPassengerJpaEntity passenger) {
        this.passengers.add(passenger);
    }

    public void setStatus(ReservationStatus status, Instant updatedAt) {
        this.status = status;
        this.updatedAt = updatedAt;
    }

    public Reservation toDomain() {
        return new Reservation(
                id,
                bookingCode,
                userId,
                flightId,
                cabinClass,
                status,
                totalAmount,
                currency,
                mealPreference,
                groundPrivilege,
                expiresAt,
                createdAt,
                updatedAt,
                passengers.stream().map(ReservationPassengerJpaEntity::toDomain).toList()
        );
    }
}
