package com.skybook.boardingpasses.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataBoardingPassRepository extends JpaRepository<BoardingPassJpaEntity, UUID> {

    @Query(value = """
            SELECT bp.* FROM boarding_passes bp
            JOIN reservation_passengers rp ON rp.id = bp.reservation_passenger_id
            WHERE rp.reservation_id = :reservationId
            ORDER BY bp.issued_at ASC
            """, nativeQuery = true)
    List<BoardingPassJpaEntity> findByReservationId(@Param("reservationId") UUID reservationId);

    @Query(value = """
            SELECT bp.* FROM boarding_passes bp
            JOIN reservation_passengers rp ON rp.id = bp.reservation_passenger_id
            JOIN reservations r ON r.id = rp.reservation_id
            WHERE r.user_id = :userId AND r.status = 'CONFIRMED'
            ORDER BY bp.issued_at DESC
            """, nativeQuery = true)
    List<BoardingPassJpaEntity> findByUserId(@Param("userId") UUID userId);
}
