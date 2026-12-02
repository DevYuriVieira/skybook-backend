package com.skybook.reservations.infrastructure;

import com.skybook.reservations.domain.ReservationStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataReservationRepository extends JpaRepository<ReservationJpaEntity, UUID> {

    @EntityGraph(attributePaths = {"passengers", "passengers.seatInventory", "passengers.seatInventory.seatLayout"})
    @Query("SELECT r FROM ReservationJpaEntity r WHERE r.id = :id")
    Optional<ReservationJpaEntity> findWithDetailsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"passengers", "passengers.seatInventory", "passengers.seatInventory.seatLayout"})
    List<ReservationJpaEntity> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @EntityGraph(attributePaths = {"passengers", "passengers.seatInventory", "passengers.seatInventory.seatLayout"})
    List<ReservationJpaEntity> findAllByIdIn(Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReservationJpaEntity r WHERE r.id = :id")
    Optional<ReservationJpaEntity> findAndLockById(@Param("id") UUID id);

    @Query(value = """
            SELECT id FROM reservations
            WHERE status = 'AWAITING_PAYMENT' AND expires_at < :now
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<UUID> claimExpiredAwaitingPaymentIds(@Param("now") Instant now, @Param("batchSize") int batchSize);

    @Modifying
    @Query("""
            UPDATE ReservationJpaEntity r
            SET r.status = :status, r.updatedAt = :updatedAt
            WHERE r.id IN :ids
            """)
    int updateStatusBulk(
            @Param("ids") Collection<UUID> ids,
            @Param("status") ReservationStatus status,
            @Param("updatedAt") Instant updatedAt
    );
}
