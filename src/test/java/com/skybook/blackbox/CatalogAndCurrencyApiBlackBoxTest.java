package com.skybook.blackbox;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.application.AirportQueryService;
import com.skybook.airports.domain.Airport;
import com.skybook.airports.presentation.AirportController;
import com.skybook.currency.application.FxRateService;
import com.skybook.currency.presentation.CurrencyController;
import com.skybook.flights.application.FlightSearchService;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.flights.presentation.FlightController;
import com.skybook.shared.exception.GlobalExceptionHandler;
import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.shared.presentation.PagedResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CatalogAndCurrencyApiBlackBoxTest {

    private FlightSearchService flightSearchService;
    private AirportQueryService airportQueryService;
    private FxRateService fxRateService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        flightSearchService = mock(FlightSearchService.class);
        airportQueryService = mock(AirportQueryService.class);
        fxRateService = mock(FxRateService.class);

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new FlightController(flightSearchService),
                        new AirportController(airportQueryService),
                        new CurrencyController(fxRateService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void searchFlightsAndGetFlightByIdReturnExpectedJsonAnd404() throws Exception {
        UUID flightId = UUID.fromString("33333333-3333-3333-3333-333333333301");
        FlightInfo flight = new FlightInfo(
                flightId,
                "SB 880",
                new Airline(UUID.randomUUID(), "SB", "Skybook Royal", "UAE"),
                new Aircraft(UUID.randomUUID(), "B777-300ER Sovereign", "Boeing", 48, false),
                new Airport("DOH", "Hamad Intl", "Doha", "Qatar", "Asia/Qatar"),
                new Airport("AKL", "Auckland Intl", "Auckland", "New Zealand", "Pacific/Auckland"),
                Instant.parse("2026-12-01T10:00:00Z"),
                Instant.parse("2026-12-02T03:00:00Z"),
                1020,
                0,
                new BigDecimal("1400.00"),
                "USD",
                FlightStatus.SCHEDULED,
                "B04",
                36
        );
        when(flightSearchService.search(any())).thenReturn(new PagedResponse<>(List.of(flight), 0, 20, 1, 1));
        when(flightSearchService.getById(flightId)).thenReturn(flight);

        mockMvc.perform(get("/api/v1/flights")
                        .param("origin", "DOH")
                        .param("destination", "AKL")
                        .param("cabinClass", "BUSINESS")
                        .param("passengers", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].flightNumber").value("SB 880"))
                .andExpect(jsonPath("$.items[0].originCode").value("DOH"))
                .andExpect(jsonPath("$.items[0].cabinClass").value("BUSINESS"))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/flights/{id}", flightId)
                        .param("cabinClass", CabinClass.FIRST.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flightNumber").value("SB 880"));

        UUID missingId = UUID.fromString("99999999-9999-9999-9999-999999999999");
        when(flightSearchService.getById(missingId)).thenThrow(new ResourceNotFoundException("Flight", missingId));

        mockMvc.perform(get("/api/v1/flights/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void airportsAndCurrenciesIncludePublicCacheHeadersAndJsonPayload() throws Exception {
        when(airportQueryService.listOrSearch("doha")).thenReturn(List.of(
                new Airport("DOH", "Hamad International", "Doha", "Qatar", "Asia/Qatar")
        ));
        when(fxRateService.getRatesFromUsd()).thenReturn(Map.of(
                "USD", new BigDecimal("1.000000"),
                "BRL", new BigDecimal("5.150000"),
                "EUR", new BigDecimal("0.920000")
        ));

        mockMvc.perform(get("/api/v1/airports").param("q", "doha"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=300")))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(jsonPath("$[0].code").value("DOH"));

        mockMvc.perform(get("/api/v1/currencies/rates"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=300")))
                .andExpect(jsonPath("$.baseCurrency").value("USD"))
                .andExpect(jsonPath("$.rates.BRL").value(5.15));
    }
}
