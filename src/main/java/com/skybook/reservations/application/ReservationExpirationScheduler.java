package com.skybook.reservations.application;

import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ReservationExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpirationScheduler.class);
    private static final int BATCH_SIZE = 100;

    private final ReservationRepositoryPort reservationRepository;
    private final SeatInventoryRepositoryPort seatInventoryRepository;

    public ReservationExpirationScheduler(
            ReservationRepositoryPort reservationRepository,
            SeatInventoryRepositoryPort seatInventoryRepository
    ) {
        this.reservationRepository = reservationRepository;
        this.seatInventoryRepository = seatInventoryRepository;
    }

    @Scheduled(fixedDelayString = "30000")
    @Transactional
    public void expirePendingReservations() {
        Instant now = Instant.now();
        List<Reservation> expired = reservationRepository.claimExpiredAwaitingPayment(now, BATCH_SIZE);
        if (expired.isEmpty()) {
            return;
        }

        List<UUID> reservationIds = expired.stream().map(Reservation::id).toList();
        List<UUID> allSeatIds = expired.stream()
                .flatMap(r -> r.passengers().stream())
                .map(PassengerAssignment::seatInventoryId)
                .distinct()
                .toList();

        reservationRepository.updateStatusBulk(reservationIds, ReservationStatus.EXPIRED, now);
        if (!allSeatIds.isEmpty()) {
            seatInventoryRepository.releaseSeats(allSeatIds);
        }
        log.info("Expired {} unpaid reservations and released {} held seats", expired.size(), allSeatIds.size());
    }
}
