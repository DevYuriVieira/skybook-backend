package com.skybook.flights.infrastructure;

import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.shared.presentation.PagedResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

@Repository
public class JpaFlightRepositoryAdapter implements FlightRepositoryPort {

    private final SpringDataFlightRepository repository;

    public JpaFlightRepositoryAdapter(SpringDataFlightRepository repository) {
        this.repository = repository;
    }

    @Override
    public PagedResponse<FlightInfo> searchScheduled(FlightSearchCriteria criteria) {
        int page = Math.max(0, criteria.page());
        int size = Math.min(Math.max(1, criteria.size()), 50);
        PageRequest pageable = PageRequest.of(page, size, resolveSort(criteria.sortBy()));

        Page<FlightJpaEntity> resultPage = repository.findAll(FlightSpecifications.matching(criteria), pageable);
        List<FlightJpaEntity> entities = resultPage.getContent();
        if (entities.isEmpty()) {
            return new PagedResponse<>(List.of(), page, size, resultPage.getTotalElements(), resultPage.getTotalPages());
        }

        List<UUID> flightIds = entities.stream().map(FlightJpaEntity::getId).toList();
        Map<UUID, Long> openSeatsByFlight = new HashMap<>();
        for (Object[] row : repository.countAvailableSeatsByFlightIds(flightIds)) {
            openSeatsByFlight.put(toUuid(row[0]), ((Number) row[1]).longValue());
        }

        List<FlightInfo> items = entities.stream()
                .map(entity -> entity.toDomain(openSeatsByFlight.getOrDefault(entity.getId(), 0L)))
                .toList();

        return new PagedResponse<>(items, page, size, resultPage.getTotalElements(), resultPage.getTotalPages());
    }

    @Override
    public Optional<FlightInfo> findById(UUID flightId) {
        return repository.findWithDetailsById(flightId)
                .map(entity -> entity.toDomain(repository.countAvailableSeats(entity.getId())));
    }

    private static UUID toUuid(Object raw) {
        if (raw instanceof UUID uuid) {
            return uuid;
        }
        if (raw instanceof byte[] bytes && bytes.length == 16) {
            java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(bytes);
            return new UUID(buf.getLong(), buf.getLong());
        }
        return UUID.fromString(raw.toString());
    }

    private Sort resolveSort(String sortBy) {
        if (sortBy == null) {
            return Sort.by(Sort.Direction.ASC, "departureUtc");
        }
        return switch (sortBy.toLowerCase(Locale.ROOT)) {
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "basePrice", "departureUtc");
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "basePrice").and(Sort.by(Sort.Direction.ASC, "departureUtc"));
            case "duration_asc" -> Sort.by(Sort.Direction.ASC, "durationMinutes", "departureUtc");
            default -> Sort.by(Sort.Direction.ASC, "departureUtc");
        };
    }
}
