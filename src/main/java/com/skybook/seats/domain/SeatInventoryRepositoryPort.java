package com.skybook.seats.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SeatInventoryRepositoryPort {

    List<FlightSeat> findByFlightId(UUID flightId);

    List<FlightSeat> findAndLockByFlightIdAndSeatNumbers(UUID flightId, List<String> seatNumbers);

    List<FlightSeat> findAndLockByIds(List<UUID> inventoryIds);

    void markHeld(List<UUID> inventoryIds, UUID userId, Instant expiresAt);

    void markBooked(List<UUID> inventoryIds);

    void releaseHeldByUser(UUID flightId, UUID userId, List<String> seatNumbers);

    void releaseSeats(List<UUID> inventoryIds);

    int releaseExpiredHolds(Instant now);
}
