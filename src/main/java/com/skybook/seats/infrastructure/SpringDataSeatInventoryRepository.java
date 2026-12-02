package com.skybook.seats.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataSeatInventoryRepository extends JpaRepository<FlightSeatInventoryJpaEntity, UUID> {

    @Query("""
            SELECT s FROM FlightSeatInventoryJpaEntity s
            JOIN FETCH s.seatLayout sl
            WHERE s.flightId = :flightId
            ORDER BY sl.rowNumber ASC, sl.columnLetter ASC
            """)
    List<FlightSeatInventoryJpaEntity> findAllByFlightIdOrdered(@Param("flightId") UUID flightId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s FROM FlightSeatInventoryJpaEntity s
            JOIN FETCH s.seatLayout sl
            WHERE s.flightId = :flightId AND sl.seatNumber IN :seatNumbers
            ORDER BY s.id ASC
            """)
    List<FlightSeatInventoryJpaEntity> findAndLockByFlightIdAndSeatNumbers(
            @Param("flightId") UUID flightId,
            @Param("seatNumbers") List<String> seatNumbers
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s FROM FlightSeatInventoryJpaEntity s
            JOIN FETCH s.seatLayout sl
            WHERE s.id IN :ids
            ORDER BY s.id ASC
            """)
    List<FlightSeatInventoryJpaEntity> findAndLockByIds(@Param("ids") List<UUID> ids);

    @Modifying
    @Query(value = """
            UPDATE flight_seat_inventory
            SET status = 'AVAILABLE', held_by_user_id = NULL, hold_expires_at = NULL, updated_at = :now
            WHERE id IN (
                SELECT id FROM flight_seat_inventory
                WHERE status = 'HELD' AND hold_expires_at <= :now
                LIMIT 200
                FOR UPDATE SKIP LOCKED
            )
            """, nativeQuery = true)
    int releaseExpiredHolds(@Param("now") Instant now);
}
