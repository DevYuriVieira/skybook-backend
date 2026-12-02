package com.skybook.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.application.AirportQueryService;
import com.skybook.airports.domain.Airport;
import com.skybook.airports.domain.AirportRepositoryPort;
import com.skybook.boardingpasses.application.BoardingPassQueryService;
import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.domain.PaymentGatewayPort.GatewayChargeCommand;
import com.skybook.payments.domain.PaymentGatewayPort.GatewayChargeResult;
import com.skybook.payments.infrastructure.SandboxPaymentGatewayAdapter;
import com.skybook.reservations.application.GetReservationUseCase;
import com.skybook.reservations.application.ReservationExpirationScheduler;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.application.ReleaseSeatsUseCase;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.application.SeatHoldExpirationScheduler;
import com.skybook.seats.application.SeatMapService;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.shared.presentation.HealthController;
import com.skybook.users.application.UserProfileService;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRepositoryPort;
import com.skybook.users.domain.UserRole;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class RemainingUseCasesUnitTest {

    @Test
    void releaseSeatsUseCaseNormalizesAndSkipsBlankInputs() {
        SeatInventoryRepositoryPort inventoryRepo = mock(SeatInventoryRepositoryPort.class);
        SeatLockPort lockPort = mock(SeatLockPort.class);
        SeatEventBroadcaster broadcaster = mock(SeatEventBroadcaster.class);
        ReleaseSeatsUseCase useCase = new ReleaseSeatsUseCase(inventoryRepo, lockPort, broadcaster);

        UUID flightId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        useCase.execute(flightId, userId, null);
        useCase.execute(flightId, userId, Arrays.asList(" ", null));
        verifyNoInteractions(inventoryRepo, lockPort, broadcaster);

        useCase.execute(flightId, userId, Arrays.asList(" 12k ", "12K", " ", "12a"));

        verify(inventoryRepo).releaseHeldByUser(flightId, userId, List.of("12A", "12K"));
        verify(lockPort).release(flightId, "12A", userId);
        verify(lockPort).release(flightId, "12K", userId);
        verify(broadcaster).publishSeatChange(flightId, "RELEASED", List.of("12A", "12K"));
    }

    @Test
    void seatMapServiceValidatesFlightExistenceAndReturnsSeatInventory() {
        FlightRepositoryPort flightRepo = mock(FlightRepositoryPort.class);
        SeatInventoryRepositoryPort seatRepo = mock(SeatInventoryRepositoryPort.class);
        SeatMapService service = new SeatMapService(flightRepo, seatRepo);

        UUID missingFlight = UUID.randomUUID();
        when(flightRepo.findById(missingFlight)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getSeatMap(missingFlight))
                .isInstanceOf(ResourceNotFoundException.class);

        UUID flightId = UUID.randomUUID();
        FlightInfo flight = new FlightInfo(
                flightId, "SB 101",
                new Airline(UUID.randomUUID(), "SB", "Skybook", "UAE"),
                new Aircraft(UUID.randomUUID(), "A380", "Airbus", 64, true),
                new Airport("GRU", "Guarulhos", "Sao Paulo", "Brazil", "America/Sao_Paulo"),
                new Airport("CDG", "Charles de Gaulle", "Paris", "France", "Europe/Paris"),
                Instant.now(), Instant.now().plusSeconds(40000), 660, 0,
                BigDecimal.TEN, "USD", FlightStatus.SCHEDULED, "G1", 20
        );
        FlightSeat seat = new FlightSeat(
                UUID.randomUUID(), flightId, UUID.randomUUID(), "1A", CabinClass.FIRST,
                1, "A", 0, 0, 0, BigDecimal.TEN, List.of(), List.of(),
                SeatStatus.AVAILABLE, null, null, 0L
        );
        when(flightRepo.findById(flightId)).thenReturn(Optional.of(flight));
        when(seatRepo.findByFlightId(flightId)).thenReturn(List.of(seat));

        assertThat(service.getSeatMap(flightId)).containsExactly(seat);
    }

    @Test
    void schedulersExpireReservationsAndTemporarySeatHoldsInBatches() {
        SeatInventoryRepositoryPort seatRepo = mock(SeatInventoryRepositoryPort.class);
        when(seatRepo.releaseExpiredHolds(any())).thenReturn(0, 4);
        SeatHoldExpirationScheduler holdScheduler = new SeatHoldExpirationScheduler(seatRepo);
        holdScheduler.releaseExpiredSeatHolds();
        holdScheduler.releaseExpiredSeatHolds();

        ReservationRepositoryPort reservationRepo = mock(ReservationRepositoryPort.class);
        ReservationExpirationScheduler resScheduler = new ReservationExpirationScheduler(reservationRepo, seatRepo);

        when(reservationRepo.claimExpiredAwaitingPayment(any(), eq(100))).thenReturn(List.of());
        resScheduler.expirePendingReservations();
        verify(reservationRepo, never()).updateStatusBulk(any(), any(), any());

        UUID resId = UUID.randomUUID();
        UUID sharedSeatId = UUID.randomUUID();
        Reservation expired = new Reservation(
                resId, "SB4455", UUID.randomUUID(), UUID.randomUUID(),
                CabinClass.ECONOMY, ReservationStatus.AWAITING_PAYMENT, BigDecimal.TEN, "USD",
                Instant.now().minusSeconds(30), Instant.now().minusSeconds(900), Instant.now(),
                List.of(
                        new PassengerAssignment(UUID.randomUUID(), sharedSeatId, "15A", "ECONOMY", "P1", "111", LocalDate.of(1990, 1, 1), "BR", null),
                        new PassengerAssignment(UUID.randomUUID(), sharedSeatId, "15A", "ECONOMY", "P2", "222", LocalDate.of(1990, 1, 1), "BR", null)
                )
        );
        when(reservationRepo.claimExpiredAwaitingPayment(any(), eq(100))).thenReturn(List.of(expired));
        resScheduler.expirePendingReservations();

        verify(reservationRepo).updateStatusBulk(eq(List.of(resId)), eq(ReservationStatus.EXPIRED), any());
        verify(seatRepo).releaseSeats(List.of(sharedSeatId));
    }

    @Test
    void airportUserBoardingPassAndReservationQueryServicesHandleAccessAndErrors() {
        AirportRepositoryPort airportRepo = mock(AirportRepositoryPort.class);
        Airport akl = new Airport("AKL", "Auckland Intl", "Auckland", "NZ", "Pacific/Auckland");
        when(airportRepo.findAll()).thenReturn(List.of(akl));
        when(airportRepo.search("akl")).thenReturn(List.of(akl));
        AirportQueryService airportService = new AirportQueryService(airportRepo);
        assertThat(airportService.listOrSearch(null)).containsExactly(akl);
        assertThat(airportService.listOrSearch("  ")).containsExactly(akl);
        assertThat(airportService.listOrSearch("akl")).containsExactly(akl);

        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        UUID ownerId = UUID.randomUUID();
        UserAccount user = new UserAccount(
                ownerId, "u@skybook.io", "h", "Old Name", "111", UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        );
        when(userRepo.findById(ownerId)).thenReturn(Optional.of(user));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        UserProfileService userService = new UserProfileService(userRepo);
        UserAccount updated = userService.updateProfile(ownerId, "  New Name ", " 222 ");
        assertThat(updated.fullName()).isEqualTo("New Name");
        assertThat(updated.phone()).isEqualTo("222");
        UUID missingUser = UUID.randomUUID();
        when(userRepo.findById(missingUser)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.getProfile(missingUser)).isInstanceOf(ResourceNotFoundException.class);

        ReservationRepositoryPort resRepo = mock(ReservationRepositoryPort.class);
        UUID resId = UUID.randomUUID();
        Reservation res = new Reservation(
                resId, "SB9K2A", ownerId, UUID.randomUUID(), CabinClass.FIRST,
                ReservationStatus.CONFIRMED, BigDecimal.TEN, "USD",
                null, Instant.now(), Instant.now(), List.of()
        );
        when(resRepo.findById(resId)).thenReturn(Optional.of(res));
        when(resRepo.findByUserId(ownerId)).thenReturn(List.of(res));
        GetReservationUseCase getRes = new GetReservationUseCase(resRepo);
        assertThat(getRes.listForUser(ownerId)).containsExactly(res);
        assertThat(getRes.getOwnedById(resId, ownerId, false)).isEqualTo(res);
        assertThat(getRes.getOwnedById(resId, UUID.randomUUID(), true)).isEqualTo(res);
        assertThatThrownBy(() -> getRes.getOwnedById(resId, UUID.randomUUID(), false))
                .isInstanceOf(ResourceNotFoundException.class);

        BoardingPassRepositoryPort bpRepo = mock(BoardingPassRepositoryPort.class);
        BoardingPass pass = new BoardingPass(
                UUID.randomUUID(), resId, UUID.randomUUID(), "BP-1", "SB9K2A",
                "Owner", "SB 215", "DXB", "LAX", Instant.now(), "1A", "FIRST", "A1", "GROUP_1", "QR", Instant.now()
        );
        when(bpRepo.findByUserId(ownerId)).thenReturn(List.of(pass));
        when(bpRepo.findByReservationId(resId)).thenReturn(List.of(pass));
        BoardingPassQueryService bpService = new BoardingPassQueryService(bpRepo, getRes);
        assertThat(bpService.listForUser(ownerId)).containsExactly(pass);
        assertThat(bpService.listForReservation(resId, ownerId, false)).containsExactly(pass);
        assertThatThrownBy(() -> bpService.listForReservation(resId, UUID.randomUUID(), false))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void sandboxPaymentGatewayAndHealthProbesCoverHealthyDegradedAndUnhealthyStates() throws Exception {
        SandboxPaymentGatewayAdapter gateway = new SandboxPaymentGatewayAdapter();
        GatewayChargeResult approved = gateway.charge(new GatewayChargeCommand(
                "idem-1", new BigDecimal("500.00"), "USD", "tok_visa", false
        ));
        assertThat(approved.succeeded()).isTrue();

        GatewayChargeResult declinedByToken = gateway.charge(new GatewayChargeCommand(
                "idem-2", new BigDecimal("500.00"), "USD", "tok_decline", false
        ));
        assertThat(declinedByToken.succeeded()).isFalse();

        GatewayChargeResult declinedByFlag = gateway.charge(new GatewayChargeCommand(
                "idem-3", new BigDecimal("500.00"), "USD", "tok_visa", true
        ));
        assertThat(declinedByFlag.succeeded()).isFalse();

        DataSource ds = mock(DataSource.class);
        Connection sqlConn = mock(Connection.class);
        when(sqlConn.isValid(2)).thenReturn(true);
        when(ds.getConnection()).thenReturn(sqlConn);

        RedisConnectionFactory redisFactory = mock(RedisConnectionFactory.class);
        RedisConnection redisConn = mock(RedisConnection.class);
        when(redisConn.ping()).thenReturn("PONG");
        when(redisFactory.getConnection()).thenReturn(redisConn);

        HealthController controller = new HealthController(Optional.of(ds), Optional.of(redisFactory));
        assertThat(controller.health().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.readiness().getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<Map<String, Object>> healthy = controller.dependencies();
        assertThat(healthy.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(healthy.getBody().get("status")).isEqualTo("HEALTHY");

        when(redisFactory.getConnection()).thenThrow(new RuntimeException("Redis down"));
        ResponseEntity<Map<String, Object>> degraded = controller.dependencies();
        assertThat(degraded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(degraded.getBody().get("status")).isEqualTo("DEGRADED");

        when(ds.getConnection()).thenThrow(new SQLException("DB offline"));
        assertThat(controller.readiness().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        ResponseEntity<Map<String, Object>> unhealthy = controller.dependencies();
        assertThat(unhealthy.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(unhealthy.getBody().get("status")).isEqualTo("UNHEALTHY");
    }
}
