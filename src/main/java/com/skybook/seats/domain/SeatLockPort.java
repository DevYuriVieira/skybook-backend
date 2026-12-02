package com.skybook.seats.domain;

import java.time.Duration;
import java.util.UUID;

public interface SeatLockPort {

    boolean tryAcquire(UUID flightId, String seatNumber, UUID userId, Duration ttl);

    void release(UUID flightId, String seatNumber, UUID userId);
}
