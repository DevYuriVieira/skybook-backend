package com.skybook.boardingpasses.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.shared.security.SecurityProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IssueBoardingPassesUseCaseTest {

    @Test
    void shouldIssueBoardingPassWithCabinGroupAndDemoQrPayload() {
        BoardingPassRepositoryPort bpRepo = mock(BoardingPassRepositoryPort.class);
        FlightRepositoryPort flightRepo = mock(FlightRepositoryPort.class);
        BoardingPassSigner signer = new BoardingPassSigner(new SecurityProperties(
                "skybook-test-secret-key-with-more-than-32-bytes-length-2026",
                3600,
                List.of("http://localhost:5173")
        ));
        IssueBoardingPassesUseCase useCase = new IssueBoardingPassesUseCase(bpRepo, flightRepo, signer);

        UUID flightId = UUID.randomUUID();
        UUID reservationId = UUID.randomUUID();
        FlightInfo flight = new FlightInfo(
                flightId, "SB 215",
                new Airline(UUID.randomUUID(), "SB", "Skybook Royal", "UAE"),
                new Aircraft(UUID.randomUUID(), "A380-800 Prestige", "Airbus", 64, true),
                new Airport("DXB", "Dubai Intl", "Dubai", "UAE", "Asia/Dubai"),
                new Airport("LAX", "Los Angeles Intl", "Los Angeles", "USA", "America/Los_Angeles"),
                Instant.now().plusSeconds(86400), Instant.now().plusSeconds(140000),
                950, 0, new BigDecimal("1180.00"), "USD", FlightStatus.SCHEDULED, "A12", 50
        );
        Reservation reservation = new Reservation(
                reservationId, "DXB99K", UUID.randomUUID(), flightId, CabinClass.PREMIUM_ECONOMY,
                ReservationStatus.CONFIRMED, new BigDecimal("2131.00"), "USD",
                Instant.now().plusSeconds(300), Instant.now(), Instant.now(),
                List.of(new PassengerAssignment(
                        UUID.randomUUID(), UUID.randomUUID(), "12A", "PREMIUM_ECONOMY",
                        "Yuri Silva", "BR998877", LocalDate.of(1996, 5, 10), "Brazilian", "yuri@skybook.io"
                ))
        );

        when(bpRepo.findByReservationId(reservationId)).thenReturn(List.of());
        when(flightRepo.findById(flightId)).thenReturn(Optional.of(flight));
        when(bpRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        List<BoardingPass> passes = useCase.issueForReservation(reservation);

        assertThat(passes).hasSize(1);
        BoardingPass pass = passes.getFirst();
        assertThat(pass.seatNumber()).isEqualTo("12A");
        assertThat(pass.originCode()).isEqualTo("DXB");
        assertThat(pass.destinationCode()).isEqualTo("LAX");
        assertThat(pass.gate()).isEqualTo("A12");
        assertThat(pass.boardingGroup()).isEqualTo("GROUP 3 - PREMIUM");
        assertThat(pass.qrPayload()).contains("SKYBOOK-V2", "DXB99K", "12A");
        assertThat(signer.verify(pass.qrPayload()).valid()).isTrue();
    }
}
