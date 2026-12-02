package com.skybook.boardingpasses.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "boarding_passes")
public class BoardingPassJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "reservation_passenger_id", nullable = false, unique = true)
    private UUID reservationPassengerId;

    @Column(name = "pass_code", nullable = false, unique = true, length = 32)
    private String passCode;

    @Column(nullable = false, length = 10)
    private String gate;

    @Column(name = "boarding_group", nullable = false, length = 20)
    private String boardingGroup;

    @Column(name = "qr_payload", nullable = false, length = 512)
    private String qrPayload;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    protected BoardingPassJpaEntity() {
    }

    public static BoardingPassJpaEntity create(
            UUID reservationPassengerId,
            String passCode,
            String gate,
            String boardingGroup,
            String qrPayload,
            Instant issuedAt
    ) {
        BoardingPassJpaEntity entity = new BoardingPassJpaEntity();
        entity.reservationPassengerId = reservationPassengerId;
        entity.passCode = passCode;
        entity.gate = gate;
        entity.boardingGroup = boardingGroup;
        entity.qrPayload = qrPayload;
        entity.issuedAt = issuedAt;
        return entity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getReservationPassengerId() {
        return reservationPassengerId;
    }

    public String getPassCode() {
        return passCode;
    }

    public String getGate() {
        return gate;
    }

    public String getBoardingGroup() {
        return boardingGroup;
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }
}
