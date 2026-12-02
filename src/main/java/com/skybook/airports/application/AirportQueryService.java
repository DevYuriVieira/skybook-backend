package com.skybook.airports.application;

import com.skybook.airports.domain.Airport;
import com.skybook.airports.domain.AirportRepositoryPort;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AirportQueryService {

    private final AirportRepositoryPort airportRepository;

    public AirportQueryService(AirportRepositoryPort airportRepository) {
        this.airportRepository = airportRepository;
    }

    @Transactional(readOnly = true)
    public List<Airport> listOrSearch(String query) {
        if (query == null || query.isBlank()) {
            return airportRepository.findAll();
        }
        return airportRepository.search(query);
    }
}
