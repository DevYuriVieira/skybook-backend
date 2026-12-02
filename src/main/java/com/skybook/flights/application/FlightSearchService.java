package com.skybook.flights.application;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.shared.presentation.PagedResponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FlightSearchService {

    private final FlightRepositoryPort flightRepository;

    public FlightSearchService(FlightRepositoryPort flightRepository) {
        this.flightRepository = flightRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<FlightInfo> search(FlightSearchCriteria criteria) {
        CabinClass cabin = criteria.cabinClass() == null ? CabinClass.ECONOMY : criteria.cabinClass();
        int passengers = Math.max(1, Math.min(criteria.passengers(), 9));
        int page = Math.max(0, criteria.page());
        int size = Math.min(Math.max(1, criteria.size()), 50);

        FlightSearchCriteria normalized = new FlightSearchCriteria(
                criteria.origin(),
                criteria.destination(),
                criteria.departureDate(),
                cabin,
                passengers,
                criteria.maxPrice(),
                criteria.maxDurationMinutes(),
                criteria.airlineCode(),
                criteria.maxStops(),
                criteria.sortBy(),
                page,
                size
        );
        return flightRepository.searchScheduled(normalized);
    }

    @Transactional(readOnly = true)
    public FlightInfo getById(UUID flightId) {
        return flightRepository.findById(flightId)
                .orElseThrow(() -> new ResourceNotFoundException("Flight", flightId));
    }
}
