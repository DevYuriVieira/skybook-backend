package com.skybook.seats.application;

import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeatMapService {

    private final FlightRepositoryPort flightRepository;
    private final SeatInventoryRepositoryPort seatInventoryRepository;

    public SeatMapService(
            FlightRepositoryPort flightRepository,
            SeatInventoryRepositoryPort seatInventoryRepository
    ) {
        this.flightRepository = flightRepository;
        this.seatInventoryRepository = seatInventoryRepository;
    }

    @Transactional(readOnly = true)
    public List<FlightSeat> getSeatMap(UUID flightId) {
        if (flightRepository.findById(flightId).isEmpty()) {
            throw new ResourceNotFoundException("Flight", flightId);
        }
        return seatInventoryRepository.findByFlightId(flightId);
    }
}
