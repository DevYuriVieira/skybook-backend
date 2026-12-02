package com.skybook.flights.infrastructure;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.seats.infrastructure.FlightSeatInventoryJpaEntity;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

public final class FlightSpecifications {

    private FlightSpecifications() {
    }

    public static Specification<FlightJpaEntity> matching(FlightSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), FlightStatus.SCHEDULED));

            if (criteria.origin() != null && !criteria.origin().isBlank()) {
                predicates.add(cb.equal(
                        cb.upper(root.get("origin").get("code")),
                        criteria.origin().trim().toUpperCase(Locale.ROOT)
                ));
            }
            if (criteria.destination() != null && !criteria.destination().isBlank()) {
                predicates.add(cb.equal(
                        cb.upper(root.get("destination").get("code")),
                        criteria.destination().trim().toUpperCase(Locale.ROOT)
                ));
            }
            if (criteria.airlineCode() != null && !criteria.airlineCode().isBlank()) {
                predicates.add(cb.equal(
                        cb.upper(root.get("airline").get("code")),
                        criteria.airlineCode().trim().toUpperCase(Locale.ROOT)
                ));
            }
            if (criteria.departureDate() != null) {
                Instant dayStart = criteria.departureDate().atStartOfDay(ZoneOffset.UTC).toInstant();
                Instant dayEnd = criteria.departureDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.greaterThanOrEqualTo(root.get("departureUtc"), dayStart));
                predicates.add(cb.lessThan(root.get("departureUtc"), dayEnd));
            }
            if (criteria.maxDurationMinutes() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("durationMinutes"), criteria.maxDurationMinutes()));
            }
            if (criteria.maxStops() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("stops"), criteria.maxStops()));
            }
            if (criteria.maxPrice() != null) {
                CabinClass cabin = criteria.cabinClass() == null ? CabinClass.ECONOMY : criteria.cabinClass();
                BigDecimal maxBase = criteria.maxPrice().divide(cabin.fareMultiplier(), 2, RoundingMode.FLOOR);
                predicates.add(cb.lessThanOrEqualTo(root.get("basePrice"), maxBase));
            }

            int requiredSeats = Math.max(1, criteria.passengers());
            Subquery<Long> openSeatsQuery = query.subquery(Long.class);
            var seatRoot = openSeatsQuery.from(FlightSeatInventoryJpaEntity.class);
            Instant now = Instant.now();
            openSeatsQuery.select(cb.count(seatRoot))
                    .where(
                            cb.equal(seatRoot.get("flightId"), root.get("id")),
                            cb.or(
                                    cb.equal(seatRoot.get("status"), SeatStatus.AVAILABLE),
                                    cb.and(
                                            cb.equal(seatRoot.get("status"), SeatStatus.HELD),
                                            cb.lessThan(seatRoot.get("holdExpiresAt"), now)
                                    )
                            )
                    );
            predicates.add(cb.greaterThanOrEqualTo(openSeatsQuery, (long) requiredSeats));

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
