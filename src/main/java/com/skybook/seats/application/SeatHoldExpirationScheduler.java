package com.skybook.seats.application;

import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SeatHoldExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(SeatHoldExpirationScheduler.class);

    private final SeatInventoryRepositoryPort seatInventoryRepository;

    public SeatHoldExpirationScheduler(SeatInventoryRepositoryPort seatInventoryRepository) {
        this.seatInventoryRepository = seatInventoryRepository;
    }

    @Scheduled(fixedDelayString = "30000")
    @Transactional
    public void releaseExpiredSeatHolds() {
        int released = seatInventoryRepository.releaseExpiredHolds(Instant.now());
        if (released > 0) {
            log.info("Released {} expired temporary seat holds", released);
        }
    }
}
