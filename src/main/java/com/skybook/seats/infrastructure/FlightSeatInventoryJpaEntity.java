package com.skybook.seats.infrastructure;

import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "flight_seat_inventory")
public class FlightSeatInventoryJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "flight_id", nullable = false)
    private UUID flightId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "seat_layout_id")
    private SeatLayoutJpaEntity seatLayout;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatStatus status;

    @Column(name = "held_by_user_id")
    private UUID heldByUserId;

    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FlightSeatInventoryJpaEntity() {
    }

    public FlightSeat toDomain() {
        return new FlightSeat(
                id,
                flightId,
                seatLayout.getId(),
                seatLayout.getSeatNumber(),
                seatLayout.getCabinClass(),
                seatLayout.getRowNumber(),
                seatLayout.getColumnLetter(),
                seatLayout.getPositionX().doubleValue(),
                seatLayout.getPositionY().doubleValue(),
                seatLayout.getPositionZ().doubleValue(),
                seatLayout.getExtraFee(),
                seatLayout.parseFeatures(),
                seatLayout.parseRestrictions(),
                status,
                heldByUserId,
                holdExpiresAt,
                version
        );
    }

    public void holdFor(UUID userId, Instant expiresAt, Instant now) {
        this.status = SeatStatus.HELD;
        this.heldByUserId = userId;
        this.holdExpiresAt = expiresAt;
        this.updatedAt = now;
    }

    public void book(Instant now) {
        this.status = SeatStatus.BOOKED;
        this.holdExpiresAt = null;
        this.updatedAt = now;
    }

    public void release(Instant now) {
        this.status = SeatStatus.AVAILABLE;
        this.heldByUserId = null;
        this.holdExpiresAt = null;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getHeldByUserId() {
        return heldByUserId;
    }

    public SeatStatus getStatus() {
        return status;
    }
}
