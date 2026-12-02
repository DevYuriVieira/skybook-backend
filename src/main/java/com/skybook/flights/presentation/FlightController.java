package com.skybook.flights.presentation;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.flights.application.FlightSearchService;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.shared.presentation.PagedResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/flights")
public class FlightController {

    private final FlightSearchService flightSearchService;

    public FlightController(FlightSearchService flightSearchService) {
        this.flightSearchService = flightSearchService;
    }

    @GetMapping
    public PagedResponse<FlightResponse> searchFlights(
            @RequestParam(required = false) String origin,
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate departureDate,
            @RequestParam(defaultValue = "ECONOMY") CabinClass cabinClass,
            @RequestParam(defaultValue = "1") int passengers,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Integer maxDurationMinutes,
            @RequestParam(required = false) String airlineCode,
            @RequestParam(required = false) Integer maxStops,
            @RequestParam(defaultValue = "departure_asc") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        FlightSearchCriteria criteria = new FlightSearchCriteria(
                origin, destination, departureDate, cabinClass, passengers,
                maxPrice, maxDurationMinutes, airlineCode, maxStops, sortBy, page, size
        );
        PagedResponse<FlightInfo> results = flightSearchService.search(criteria);
        return new PagedResponse<>(
                results.items().stream().map(f -> FlightResponse.from(f, cabinClass)).toList(),
                results.page(),
                results.size(),
                results.totalElements(),
                results.totalPages()
        );
    }

    @GetMapping("/{flightId}")
    public FlightResponse getFlight(
            @PathVariable UUID flightId,
            @RequestParam(defaultValue = "ECONOMY") CabinClass cabinClass
    ) {
        return FlightResponse.from(flightSearchService.getById(flightId), cabinClass);
    }
}
