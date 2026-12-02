package com.skybook.flights.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataFlightRepository
        extends JpaRepository<FlightJpaEntity, UUID>, JpaSpecificationExecutor<FlightJpaEntity> {

    @Override
    @EntityGraph(attributePaths = {"airline", "aircraft", "origin", "destination"})
    Page<FlightJpaEntity> findAll(Specification<FlightJpaEntity> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"airline", "aircraft", "origin", "destination"})
    @Query("SELECT f FROM FlightJpaEntity f WHERE f.id = :flightId")
    Optional<FlightJpaEntity> findWithDetailsById(@Param("flightId") UUID flightId);

    @Query(value = """
            SELECT flight_id, COUNT(*)
            FROM flight_seat_inventory
            WHERE flight_id IN (:flightIds)
              AND (status = 'AVAILABLE' OR (status = 'HELD' AND hold_expires_at < NOW()))
            GROUP BY flight_id
            """, nativeQuery = true)
    List<Object[]> countAvailableSeatsByFlightIds(@Param("flightIds") Collection<UUID> flightIds);

    @Query(value = """
            SELECT COUNT(*) FROM flight_seat_inventory
            WHERE flight_id = :flightId
              AND (status = 'AVAILABLE' OR (status = 'HELD' AND hold_expires_at < NOW()))
            """, nativeQuery = true)
    long countAvailableSeats(@Param("flightId") UUID flightId);
}
