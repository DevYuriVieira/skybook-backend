package com.skybook.reservations.application;

import com.skybook.notifications.domain.NotificationPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelReservationUseCase {

    private final ReservationRepositoryPort reservationRepository;
    private final SeatInventoryRepositoryPort seatInventoryRepository;
    private final SeatLockPort seatLockPort;
    private final NotificationPort notificationPort;
    private final Optional<SeatEventBroadcaster> seatEventBroadcaster;

    public CancelReservationUseCase(
            ReservationRepositoryPort reservationRepository,
            SeatInventoryRepositoryPort seatInventoryRepository,
            SeatLockPort seatLockPort,
            NotificationPort notificationPort
    ) {
        this(reservationRepository, seatInventoryRepository, seatLockPort, notificationPort, Optional.empty());
    }

    @Autowired
    public CancelReservationUseCase(
            ReservationRepositoryPort reservationRepository,
            SeatInventoryRepositoryPort seatInventoryRepository,
            SeatLockPort seatLockPort,
            NotificationPort notificationPort,
            Optional<SeatEventBroadcaster> seatEventBroadcaster
    ) {
        this.reservationRepository = reservationRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.seatLockPort = seatLockPort;
        this.notificationPort = notificationPort;
        this.seatEventBroadcaster = seatEventBroadcaster;
    }

    @Transactional
    public Reservation execute(UUID reservationId, UUID requestingUserId, boolean isAdmin) {
        Reservation reservation = reservationRepository.findAndLockById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", reservationId));

        if (!isAdmin && !reservation.userId().equals(requestingUserId)) {
            throw new ResourceNotFoundException("Reservation", reservationId);
        }
        if (!reservation.canBeCancelled()) {
            throw new ConflictException("INVALID_RESERVATION_STATE",
                    "Reservation in state " + reservation.status() + " cannot be cancelled");
        }

        Instant now = Instant.now();
        reservationRepository.updateStatus(reservationId, ReservationStatus.CANCELLED, now);

        List<UUID> seatIds = reservation.passengers().stream()
                .map(PassengerAssignment::seatInventoryId)
                .toList();
        seatInventoryRepository.releaseSeats(seatIds);

        reservation.passengers().forEach(p ->
                seatLockPort.release(reservation.flightId(), p.seatNumber(), reservation.userId())
        );
        List<String> releasedSeats = reservation.passengers().stream()
                .map(PassengerAssignment::seatNumber)
                .toList();
        seatEventBroadcaster.ifPresent(b -> b.publishSeatChange(reservation.flightId(), "RELEASED", releasedSeats));

        notificationPort.notifyReservationCancelled(reservation.id(), reservation.bookingCode());
        return reservationRepository.findById(reservationId).orElse(reservation);
    }
}
