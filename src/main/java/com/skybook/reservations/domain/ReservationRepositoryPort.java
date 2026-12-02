package com.skybook.reservations.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepositoryPort {

    Reservation save(Reservation reservation);

    Optional<Reservation> findById(UUID reservationId);

    Optional<Reservation> findAndLockById(UUID reservationId);

    List<Reservation> findByUserId(UUID userId);

    List<Reservation> claimExpiredAwaitingPayment(Instant now, int batchSize);

    void updateStatus(UUID reservationId, ReservationStatus status, Instant updatedAt);

    void updateStatusBulk(List<UUID> reservationIds, ReservationStatus status, Instant updatedAt);
}
