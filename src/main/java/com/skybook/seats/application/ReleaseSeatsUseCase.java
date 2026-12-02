package com.skybook.seats.application;

import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReleaseSeatsUseCase {

    private final SeatInventoryRepositoryPort seatInventoryRepository;
    private final SeatLockPort seatLockPort;
    private final SeatEventBroadcaster seatEventBroadcaster;

    public ReleaseSeatsUseCase(
            SeatInventoryRepositoryPort seatInventoryRepository,
            SeatLockPort seatLockPort,
            SeatEventBroadcaster seatEventBroadcaster
    ) {
        this.seatInventoryRepository = seatInventoryRepository;
        this.seatLockPort = seatLockPort;
        this.seatEventBroadcaster = seatEventBroadcaster;
    }

    @Transactional
    public void execute(UUID flightId, UUID userId, List<String> rawSeatNumbers) {
        if (rawSeatNumbers == null || rawSeatNumbers.isEmpty()) {
            return;
        }
        List<String> seatNumbers = rawSeatNumbers.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .sorted()
                .toList();
        if (seatNumbers.isEmpty()) {
            return;
        }
        seatInventoryRepository.releaseHeldByUser(flightId, userId, seatNumbers);
        seatNumbers.forEach(seat -> seatLockPort.release(flightId, seat, userId));
        seatEventBroadcaster.publishSeatChange(flightId, "RELEASED", seatNumbers);
    }
}
