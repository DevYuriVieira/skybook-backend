package com.skybook.reservations.infrastructure;

import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.infrastructure.FlightSeatInventoryJpaEntity;
import com.skybook.seats.infrastructure.SpringDataSeatInventoryRepository;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

@Repository
public class JpaReservationRepositoryAdapter implements ReservationRepositoryPort {

    private final SpringDataReservationRepository reservationRepository;
    private final SpringDataSeatInventoryRepository seatInventoryRepository;

    public JpaReservationRepositoryAdapter(
            SpringDataReservationRepository reservationRepository,
            SpringDataSeatInventoryRepository seatInventoryRepository
    ) {
        this.reservationRepository = reservationRepository;
        this.seatInventoryRepository = seatInventoryRepository;
    }

    @Override
    public Reservation save(Reservation reservation) {
        ReservationJpaEntity entity = ReservationJpaEntity.create(reservation);
        List<UUID> seatIds = reservation.passengers().stream()
                .map(PassengerAssignment::seatInventoryId)
                .toList();
        Map<UUID, FlightSeatInventoryJpaEntity> seatMap = seatInventoryRepository.findAllById(seatIds).stream()
                .collect(Collectors.toMap(FlightSeatInventoryJpaEntity::getId, Function.identity()));

        Instant now = reservation.createdAt();
        for (PassengerAssignment passenger : reservation.passengers()) {
            FlightSeatInventoryJpaEntity seatEntity = seatMap.get(passenger.seatInventoryId());
            if (seatEntity == null) {
                throw new ResourceNotFoundException("SeatInventory", passenger.seatInventoryId());
            }
            entity.addPassenger(ReservationPassengerJpaEntity.create(entity, seatEntity, passenger, now));
        }

        return reservationRepository.saveAndFlush(entity).toDomain();
    }

    @Override
    public Optional<Reservation> findById(UUID reservationId) {
        return reservationRepository.findWithDetailsById(reservationId).map(ReservationJpaEntity::toDomain);
    }

    @Override
    public Optional<Reservation> findAndLockById(UUID reservationId) {
        return reservationRepository.findAndLockById(reservationId).map(ReservationJpaEntity::toDomain);
    }

    @Override
    public List<Reservation> findByUserId(UUID userId) {
        return reservationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(ReservationJpaEntity::toDomain)
                .toList();
    }

    @Override
    public List<Reservation> claimExpiredAwaitingPayment(Instant now, int batchSize) {
        List<UUID> ids = reservationRepository.claimExpiredAwaitingPaymentIds(now, batchSize);
        if (ids.isEmpty()) {
            return List.of();
        }
        return reservationRepository.findAllByIdIn(ids).stream()
                .map(ReservationJpaEntity::toDomain)
                .toList();
    }

    @Override
    public void updateStatus(UUID reservationId, ReservationStatus status, Instant updatedAt) {
        ReservationJpaEntity entity = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", reservationId));
        entity.setStatus(status, updatedAt);
        reservationRepository.save(entity);
    }

    @Override
    public void updateStatusBulk(List<UUID> reservationIds, ReservationStatus status, Instant updatedAt) {
        if (reservationIds.isEmpty()) {
            return;
        }
        reservationRepository.updateStatusBulk(reservationIds, status, updatedAt);
    }
}
