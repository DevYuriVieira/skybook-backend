package com.skybook.airports.presentation;

import com.skybook.airports.application.AirportQueryService;
import com.skybook.airports.domain.Airport;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/airports")
public class AirportController {

    private final AirportQueryService airportQueryService;

    public AirportController(AirportQueryService airportQueryService) {
        this.airportQueryService = airportQueryService;
    }

    @GetMapping
    public ResponseEntity<List<AirportResponse>> listAirports(
            @RequestParam(name = "q", required = false) String query
    ) {
        List<AirportResponse> items = airportQueryService.listOrSearch(query).stream()
                .map(AirportResponse::from)
                .toList();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(items);
    }

    public record AirportResponse(String code, String name, String city, String country, String timezone) {
        public static AirportResponse from(Airport a) {
            return new AirportResponse(a.code(), a.name(), a.city(), a.country(), a.timezone());
        }
    }
}
