package com.skybook.seats.application;

import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.DomainException;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HoldSeatsUseCase {

    private final SeatInventoryRepositoryPort seatInventoryRepository;
    private final SeatLockPort seatLockPort;
    private final ReservationProperties reservationProperties;
    private final SeatEventBroadcaster seatEventBroadcaster;

    public HoldSeatsUseCase(
            SeatInventoryRepositoryPort seatInventoryRepository,
            SeatLockPort seatLockPort,
            ReservationProperties reservationProperties,
            SeatEventBroadcaster seatEventBroadcaster
    ) {
        this.seatInventoryRepository = seatInventoryRepository;
        this.seatLockPort = seatLockPort;
        this.reservationProperties = reservationProperties;
        this.seatEventBroadcaster = seatEventBroadcaster;
    }

    @Transactional
    public HoldResult execute(UUID flightId, UUID userId, List<String> rawSeatNumbers) {
        List<String> seatNumbers = normalizeAndSort(rawSeatNumbers);
        if (seatNumbers.isEmpty() || seatNumbers.size() > 6) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_SEAT_SELECTION",
                    "You must select between 1 and 6 seats");
        }

        Duration ttl = Duration.ofSeconds(reservationProperties.seatHoldTtlSeconds());
        List<String> acquiredLocks = new ArrayList<>();
        try {
            for (String seatNumber : seatNumbers) {
                if (!seatLockPort.tryAcquire(flightId, seatNumber, userId, ttl)) {
                    throw new ConflictException("SEAT_HELD_BY_ANOTHER_USER",
                            "Seat " + seatNumber + " is currently held by another passenger");
                }
                acquiredLocks.add(seatNumber);
            }

            List<FlightSeat> lockedSeats = seatInventoryRepository.findAndLockByFlightIdAndSeatNumbers(
                    flightId, seatNumbers
            );
            if (lockedSeats.size() != seatNumbers.size()) {
                throw new ResourceNotFoundException("Seat", String.join(",", seatNumbers));
            }

            Instant now = Instant.now();
            for (FlightSeat seat : lockedSeats) {
                if (!seat.canBeHeldBy(userId, now)) {
                    throw new ConflictException("SEAT_UNAVAILABLE",
                            "Seat " + seat.seatNumber() + " is no longer available");
                }
            }

            Instant expiresAt = now.plus(ttl);
            List<UUID> inventoryIds = lockedSeats.stream().map(FlightSeat::inventoryId).toList();
            seatInventoryRepository.markHeld(inventoryIds, userId, expiresAt);
            seatEventBroadcaster.publishSeatChange(flightId, "HELD", seatNumbers);

            return new HoldResult(flightId, seatNumbers, expiresAt);
        } catch (RuntimeException ex) {
            acquiredLocks.forEach(seatNumber -> seatLockPort.release(flightId, seatNumber, userId));
            throw ex;
        }
    }

    private List<String> normalizeAndSort(List<String> rawSeatNumbers) {
        if (rawSeatNumbers == null) {
            return List.of();
        }
        return rawSeatNumbers.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .sorted()
                .toList();
    }

    public record HoldResult(UUID flightId, List<String> seatNumbers, Instant expiresAt) {
    }
}
