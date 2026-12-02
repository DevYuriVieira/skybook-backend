package com.skybook.reservations.infrastructure;

import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.seats.infrastructure.FlightSeatInventoryJpaEntity;
import com.skybook.shared.security.PiiCryptoConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "reservation_passengers")
public class ReservationPassengerJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id")
    private ReservationJpaEntity reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_inventory_id")
    private FlightSeatInventoryJpaEntity seatInventory;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Convert(converter = PiiCryptoConverter.class)
    @Column(name = "document_number", nullable = false, length = 255)
    private String documentNumber;

    @Column(name = "birth_date", nullable = false)
    private LocalDate birthDate;

    @Column(nullable = false, length = 60)
    private String nationality;

    @Column(length = 180)
    private String email;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReservationPassengerJpaEntity() {
    }

    public static ReservationPassengerJpaEntity create(
            ReservationJpaEntity reservation,
            FlightSeatInventoryJpaEntity seatInventory,
            PassengerAssignment assignment,
            Instant now
    ) {
        ReservationPassengerJpaEntity entity = new ReservationPassengerJpaEntity();
        entity.reservation = reservation;
        entity.seatInventory = seatInventory;
        entity.fullName = assignment.fullName();
        entity.documentNumber = assignment.documentNumber();
        entity.birthDate = assignment.birthDate();
        entity.nationality = assignment.nationality();
        entity.email = assignment.email();
        entity.createdAt = now;
        return entity;
    }

    public PassengerAssignment toDomain() {
        var seat = seatInventory.toDomain();
        return new PassengerAssignment(
                id,
                seat.inventoryId(),
                seat.seatNumber(),
                seat.cabinClass().name(),
                fullName,
                documentNumber,
                birthDate,
                nationality,
                email
        );
    }

    public UUID getId() {
        return id;
    }
}
