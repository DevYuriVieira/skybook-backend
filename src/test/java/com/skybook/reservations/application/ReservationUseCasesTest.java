package com.skybook.reservations.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import com.skybook.currency.application.FxRateService;
import com.skybook.currency.infrastructure.SpringDataFxRateRepository;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.notifications.domain.NotificationPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.reservations.application.CreateReservationUseCase.PassengerInput;
import com.skybook.reservations.domain.BookingCodeGenerator;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.application.ReservationProperties;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReservationUseCasesTest {

    private FlightRepositoryPort flightRepository;
    private SeatInventoryRepositoryPort seatRepository;
    private SeatLockPort seatLockPort;
    private ReservationRepositoryPort reservationRepository;
    private NotificationPort notificationPort;

    private CreateReservationUseCase createUseCase;
    private GetReservationUseCase getUseCase;
    private CancelReservationUseCase cancelUseCase;

    @BeforeEach
    void setUp() {
        flightRepository = mock(FlightRepositoryPort.class);
        seatRepository = mock(SeatInventoryRepositoryPort.class);
        seatLockPort = mock(SeatLockPort.class);
        reservationRepository = mock(ReservationRepositoryPort.class);
        notificationPort = mock(NotificationPort.class);

        createUseCase = new CreateReservationUseCase(
                flightRepository, seatRepository, seatLockPort, reservationRepository,
                new BookingCodeGenerator(), new ReservationProperties(600)
        );
        getUseCase = new GetReservationUseCase(reservationRepository);
        cancelUseCase = new CancelReservationUseCase(
                reservationRepository, seatRepository, seatLockPort, notificationPort
        );
    }

    @Test
    void shouldCalculateAuthoritativeTotalAmountOnBackend() {
        UUID userId = UUID.randomUUID();
        UUID flightId = UUID.randomUUID();
        UUID seatInvId = UUID.randomUUID();

        FlightInfo flight = new FlightInfo(
                flightId, "SB 215",
                new Airline(UUID.randomUUID(), "SB", "Skybook Royal", "UAE"),
                new Aircraft(UUID.randomUUID(), "A380-800", "Airbus", 64, true),
                new Airport("DXB", "Dubai Intl", "Dubai", "UAE", "Asia/Dubai"),
                new Airport("LAX", "Los Angeles Intl", "Los Angeles", "USA", "America/Los_Angeles"),
                Instant.now().plusSeconds(86400), Instant.now().plusSeconds(140000),
                950, 0, new BigDecimal("1000.00"), "USD", FlightStatus.SCHEDULED, "A12", 50
        );
        FlightSeat seat12A = new FlightSeat(
                seatInvId, flightId, UUID.randomUUID(), "12A", CabinClass.PREMIUM_ECONOMY,
                12, "A", -2.35, 0, 4.9, new BigDecimal("420.00"),
                List.of("WINDOW"), List.of(), SeatStatus.AVAILABLE, null, null, 0L
        );

        when(flightRepository.findById(flightId)).thenReturn(Optional.of(flight));
        when(seatLockPort.tryAcquire(eq(flightId), eq("12A"), eq(userId), any())).thenReturn(true);
        when(seatRepository.findAndLockByFlightIdAndSeatNumbers(flightId, List.of("12A")))
                .thenReturn(List.of(seat12A));
        when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PassengerInput passenger = new PassengerInput(
                "12A", "Yuri Silva", "BR123456", LocalDate.of(1996, 5, 10), "Brazilian", "yuri@skybook.io"
        );
        Reservation created = createUseCase.execute(userId, flightId, List.of(passenger));

        assertThat(created.totalAmount()).isEqualByComparingTo("1870.00");
        assertThat(created.status()).isEqualTo(ReservationStatus.AWAITING_PAYMENT);
        assertThat(created.bookingCode()).hasSize(6);
    }

    @Test
    void shouldEnforceOwnershipAndReleaseSeatsOnCancellation() {
        UUID ownerId = UUID.randomUUID();
        UUID intruderId = UUID.randomUUID();
        UUID reservationId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();
        UUID flightId = UUID.randomUUID();

        Reservation existing = new Reservation(
                reservationId, "SB9K2A", ownerId, flightId, CabinClass.FIRST,
                ReservationStatus.CONFIRMED, new BigDecimal("5000.00"), "USD",
                Instant.now().plusSeconds(300), Instant.now(), Instant.now(),
                List.of(new PassengerAssignment(
                        UUID.randomUUID(), seatId, "1A", "FIRST", "Yuri", "DOC1",
                        LocalDate.of(1996, 5, 10), "BR", "yuri@skybook.io"
                ))
        );

        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(existing));
        when(reservationRepository.findAndLockById(reservationId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> getUseCase.getOwnedById(reservationId, intruderId, false))
                .isInstanceOf(ResourceNotFoundException.class);

        cancelUseCase.execute(reservationId, ownerId, false);
        verify(reservationRepository).updateStatus(eq(reservationId), eq(ReservationStatus.CANCELLED), any());
        verify(seatRepository).releaseSeats(List.of(seatId));
        verify(notificationPort).notifyReservationCancelled(reservationId, "SB9K2A");
    }

    @Test
    void shouldPersistBrlMultiCurrencyTotalAndOnboardPreferences() {
        SpringDataFxRateRepository fxRepo = mock(SpringDataFxRateRepository.class);
        when(fxRepo.findAll()).thenReturn(List.of());
        FxRateService fxService = new FxRateService(fxRepo, Optional.empty());
        CreateReservationUseCase multiUseCase = new CreateReservationUseCase(
                flightRepository, seatRepository, seatLockPort, reservationRepository,
                new BookingCodeGenerator(), new ReservationProperties(600), Optional.of(fxService)
        );

        UUID userId = UUID.randomUUID();
        UUID flightId = UUID.randomUUID();
        FlightInfo flight = new FlightInfo(
                flightId, "SB 502",
                new Airline(UUID.randomUUID(), "SB", "Skybook Royal", "UAE"),
                new Aircraft(UUID.randomUUID(), "A380-800", "Airbus", 64, true),
                new Airport("LHR", "Heathrow", "London", "UK", "Europe/London"),
                new Airport("DOH", "Hamad", "Doha", "Qatar", "Asia/Qatar"),
                Instant.now().plusSeconds(86400), Instant.now().plusSeconds(120000),
                420, 0, new BigDecimal("1000.00"), "USD", FlightStatus.SCHEDULED, "B14", 40
        );
        FlightSeat seat = new FlightSeat(
                UUID.randomUUID(), flightId, UUID.randomUUID(), "4A", CabinClass.BUSINESS,
                4, "A", -2.10, 0, -7.5, new BigDecimal("1250.00"),
                List.of("WINDOW"), List.of(), SeatStatus.AVAILABLE, null, null, 0L
        );

        when(flightRepository.findById(flightId)).thenReturn(Optional.of(flight));
        when(seatLockPort.tryAcquire(eq(flightId), eq("4A"), eq(userId), any())).thenReturn(true);
        when(seatRepository.findAndLockByFlightIdAndSeatNumbers(flightId, List.of("4A"))).thenReturn(List.of(seat));
        when(reservationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PassengerInput passenger = new PassengerInput(
                "4A", "Yuri Silva", "BR8839201", LocalDate.of(1996, 5, 10), "Brazilian", "yuri@skybook.io"
        );
        Reservation created = multiUseCase.execute(
                userId, flightId, List.of(passenger), "BRL", "HALAL_ARABIAN", "CHAUFFEUR_TRANSFER"
        );

        assertThat(created.currency()).isEqualTo("BRL");
        assertThat(created.mealPreference()).isEqualTo("HALAL_ARABIAN");
        assertThat(created.groundPrivilege()).isEqualTo("CHAUFFEUR_TRANSFER");
        assertThat(created.totalAmount()).isEqualByComparingTo("19827.50");
    }
}
