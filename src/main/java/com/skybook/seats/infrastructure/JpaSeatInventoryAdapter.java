package com.skybook.seats.infrastructure;

import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaSeatInventoryAdapter implements SeatInventoryRepositoryPort {

    private final SpringDataSeatInventoryRepository repository;

    public JpaSeatInventoryAdapter(SpringDataSeatInventoryRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<FlightSeat> findByFlightId(UUID flightId) {
        return repository.findAllByFlightIdOrdered(flightId).stream()
                .map(FlightSeatInventoryJpaEntity::toDomain)
                .toList();
    }

    @Override
    public List<FlightSeat> findAndLockByFlightIdAndSeatNumbers(UUID flightId, List<String> seatNumbers) {
        return repository.findAndLockByFlightIdAndSeatNumbers(flightId, seatNumbers).stream()
                .map(FlightSeatInventoryJpaEntity::toDomain)
                .toList();
    }

    @Override
    public List<FlightSeat> findAndLockByIds(List<UUID> inventoryIds) {
        return repository.findAndLockByIds(inventoryIds).stream()
                .map(FlightSeatInventoryJpaEntity::toDomain)
                .toList();
    }

    @Override
    public void markHeld(List<UUID> inventoryIds, UUID userId, Instant expiresAt) {
        Instant now = Instant.now();
        List<FlightSeatInventoryJpaEntity> entities = repository.findAllById(inventoryIds);
        entities.forEach(e -> e.holdFor(userId, expiresAt, now));
        repository.saveAll(entities);
    }

    @Override
    public void markBooked(List<UUID> inventoryIds) {
        Instant now = Instant.now();
        List<FlightSeatInventoryJpaEntity> entities = repository.findAllById(inventoryIds);
        entities.forEach(e -> e.book(now));
        repository.saveAll(entities);
    }

    @Override
    public void releaseHeldByUser(UUID flightId, UUID userId, List<String> seatNumbers) {
        Instant now = Instant.now();
        List<FlightSeatInventoryJpaEntity> locked = repository.findAndLockByFlightIdAndSeatNumbers(flightId, seatNumbers);
        for (FlightSeatInventoryJpaEntity seat : locked) {
            if (seat.getStatus() == SeatStatus.HELD && userId.equals(seat.getHeldByUserId())) {
                seat.release(now);
            }
        }
        repository.saveAll(locked);
    }

    @Override
    public void releaseSeats(List<UUID> inventoryIds) {
        Instant now = Instant.now();
        List<FlightSeatInventoryJpaEntity> entities = repository.findAndLockByIds(inventoryIds);
        entities.forEach(e -> e.release(now));
        repository.saveAll(entities);
    }

    @Override
    public int releaseExpiredHolds(Instant now) {
        return repository.releaseExpiredHolds(now);
    }
}
