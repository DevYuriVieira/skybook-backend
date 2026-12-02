package com.skybook.flights.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.shared.presentation.PagedResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FlightSearchServiceTest {

    @Test
    void shouldNormalizeBoundsAndDelegateSqlSearchToRepository() {
        FlightRepositoryPort repository = mock(FlightRepositoryPort.class);
        Airline royal = new Airline(UUID.randomUUID(), "SB", "Skybook Royal", "UAE");
        Aircraft a380 = new Aircraft(UUID.randomUUID(), "A380-800 Prestige", "Airbus", 64, true);
        Airport dxb = new Airport("DXB", "Dubai Intl", "Dubai", "UAE", "Asia/Dubai");
        Airport lax = new Airport("LAX", "Los Angeles Intl", "Los Angeles", "USA", "America/Los_Angeles");

        FlightInfo flight = new FlightInfo(
                UUID.randomUUID(), "SB 219", royal, a380, dxb, lax,
                Instant.now().plusSeconds(90000), Instant.now().plusSeconds(150000),
                980, 0, new BigDecimal("900.00"), "USD", FlightStatus.SCHEDULED, "A14", 35
        );
        PagedResponse<FlightInfo> expected = new PagedResponse<>(List.of(flight), 0, 50, 1, 1);
        when(repository.searchScheduled(any())).thenReturn(expected);

        FlightSearchService service = new FlightSearchService(repository);
        FlightSearchCriteria criteria = new FlightSearchCriteria(
                "DXB", "LAX", null, null, 0,
                null, null, "SB", 0, "price_asc", -2, 200
        );

        PagedResponse<FlightInfo> result = service.search(criteria);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().flightNumber()).isEqualTo("SB 219");

        ArgumentCaptor<FlightSearchCriteria> captor = ArgumentCaptor.forClass(FlightSearchCriteria.class);
        verify(repository).searchScheduled(captor.capture());
        assertThat(captor.getValue().cabinClass()).isEqualTo(CabinClass.ECONOMY);
        assertThat(captor.getValue().passengers()).isEqualTo(1);
        assertThat(captor.getValue().page()).isEqualTo(0);
        assertThat(captor.getValue().size()).isEqualTo(50);
    }
}
