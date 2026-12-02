package com.skybook.flights.domain;

import com.skybook.shared.presentation.PagedResponse;
import java.util.Optional;
import java.util.UUID;

public interface FlightRepositoryPort {

    PagedResponse<FlightInfo> searchScheduled(FlightSearchCriteria criteria);

    Optional<FlightInfo> findById(UUID flightId);
}
