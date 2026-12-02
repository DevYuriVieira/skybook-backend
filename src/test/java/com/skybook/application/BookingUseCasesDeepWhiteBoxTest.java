package com.skybook.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import com.skybook.boardingpasses.application.BoardingPassSigner;
import com.skybook.boardingpasses.application.IssueBoardingPassesUseCase;
import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.boardingpasses.domain.BoardingPassRepositoryPort;
import com.skybook.currency.application.FxRateService;
import com.skybook.flights.application.FlightSearchService;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightRepositoryPort;
import com.skybook.flights.domain.FlightSearchCriteria;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.notifications.domain.NotificationPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.application.PaymentTransactionCoordinator;
import com.skybook.payments.application.PaymentTransactionCoordinator.PreparedPayment;
import com.skybook.payments.application.ProcessPaymentUseCase;
import com.skybook.payments.domain.PaymentGatewayPort;
import com.skybook.payments.domain.PaymentGatewayPort.GatewayChargeResult;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.reservations.application.CancelReservationUseCase;
import com.skybook.reservations.application.CreateReservationUseCase;
import com.skybook.reservations.application.CreateReservationUseCase.PassengerInput;
import com.skybook.reservations.domain.BookingCodeGenerator;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.application.HoldSeatsUseCase;
import com.skybook.seats.application.ReservationProperties;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.DomainException;
import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.shared.presentation.PagedResponse;
import com.skybook.shared.security.SecurityProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BookingUseCasesDeepWhiteBoxTest {

    private static final Instant NOW = Instant.now();

    private static FlightInfo sampleFlight(UUID flightId) {
        return new FlightInfo(
                flightId, "SB 215",
                new Airline(UUID.randomUUID(), "SB", "Skybook", "UAE"),
                new Aircraft(UUID.randomUUID(), "A380-800", "Airbus", 64, true),
                new Airport("DXB", "Dubai Intl", "Dubai", "UAE", "Asia/Dubai"),
                new Airport("LAX", "Los Angeles", "Los Angeles", "USA", "America/Los_Angeles"),
                NOW.plusSeconds(3600), NOW.plusSeconds(57600),
                900, 0, new BigDecimal("1000.00"), "USD", FlightStatus.SCHEDULED, "A12", 48L
        );
    }

    private static FlightSeat sampleSeat(UUID flightId, String num, CabinClass cabin, SeatStatus status, UUID heldBy) {
        return new FlightSeat(
                UUID.randomUUID(), flightId, UUID.randomUUID(), num, cabin,
                1, "A", 0.0, 0.0, 0.0, new BigDecimal("100.00"),
                List.of("WINDOW"), List.of(), status, heldBy, NOW.plusSeconds(600), 1L
        );
    }

    private static PassengerInput pax(String seatNumber) {
        return new PassengerInput(
                seatNumber, "Ana Silva", "BR123456",
                LocalDate.of(1992, 3, 14), "Brazil", "ana@skybook.io"
        );
    }

    @Nested
    class CreateReservationDeepBranches {

        private final FlightRepositoryPort flightRepo = mock(FlightRepositoryPort.class);
        private final SeatInventoryRepositoryPort seatRepo = mock(SeatInventoryRepositoryPort.class);
        private final ReservationRepositoryPort reservationRepo = mock(ReservationRepositoryPort.class);
        private final SeatLockPort lockPort = mock(SeatLockPort.class);
        private final BookingCodeGenerator codeGen = mock(BookingCodeGenerator.class);
        private final FxRateService fxService = mock(FxRateService.class);

        private CreateReservationUseCase useCase() {
            return new CreateReservationUseCase(
                    flightRepo, seatRepo, lockPort, reservationRepo,
                    codeGen, new ReservationProperties(600), Optional.of(fxService)
            );
        }

        @Test
        void validatesPassengerCountDuplicatesPreferencesAndMissingFlight() {
            UUID uid = UUID.randomUUID();
            UUID fid = UUID.randomUUID();
            CreateReservationUseCase uc = useCase();

            assertThatThrownBy(() -> uc.execute(uid, fid, List.of()))
                    .isInstanceOf(DomainException.class)
                    .hasMessageContaining("between 1 and 6");

            List<PassengerInput> seven = List.of(
                    pax("1A"), pax("1B"), pax("2A"), pax("2B"), pax("3A"), pax("3B"), pax("4A")
            );
            assertThatThrownBy(() -> uc.execute(uid, fid, seven))
                    .isInstanceOf(DomainException.class);

            when(flightRepo.findById(fid)).thenReturn(Optional.empty());
            when(fxService.normalizeCurrency(any())).thenReturn("USD");
            assertThatThrownBy(() -> uc.execute(uid, fid, List.of(pax("12A"))))
                    .isInstanceOf(ResourceNotFoundException.class);

            when(flightRepo.findById(fid)).thenReturn(Optional.of(sampleFlight(fid)));
            assertThatThrownBy(() -> uc.execute(uid, fid, List.of(pax("12a"), pax(" 12A "))))
                    .isInstanceOf(DomainException.class)
                    .extracting(ex -> ((DomainException) ex).getCode())
                    .isEqualTo("DUPLICATE_SEAT_IN_REQUEST");

            assertThatThrownBy(() -> uc.execute(uid, fid, List.of(pax("12A")), "USD", "INVALID_MEAL", null))
                    .isInstanceOf(DomainException.class)
                    .extracting(ex -> ((DomainException) ex).getCode())
                    .isEqualTo("INVALID_PREFERENCE");

            assertThatThrownBy(() -> uc.execute(uid, fid, List.of(pax("12A")), "USD", "SEASONAL_TASTING", "BAD_PRIV"))
                    .isInstanceOf(DomainException.class)
                    .extracting(ex -> ((DomainException) ex).getCode())
                    .isEqualTo("INVALID_PREFERENCE");
        }

        @Test
        void enforcesRedisLockAndSeatAvailabilityBeforeSavingWithFx() {
            UUID uid = UUID.randomUUID();
            UUID other = UUID.randomUUID();
            UUID fid = UUID.randomUUID();
            FlightInfo flight = sampleFlight(fid);
            when(flightRepo.findById(fid)).thenReturn(Optional.of(flight));
            when(fxService.normalizeCurrency("BRL")).thenReturn("BRL");

            CreateReservationUseCase uc = useCase();

            when(lockPort.tryAcquire(eq(fid), eq("12A"), eq(uid), any())).thenReturn(false);
            assertThatThrownBy(() -> uc.execute(uid, fid, List.of(pax("12A")), "BRL", "HALAL_ARABIAN", "CHAUFFEUR_TRANSFER"))
                    .isInstanceOf(ConflictException.class)
                    .extracting(ex -> ((ConflictException) ex).getCode())
                    .isEqualTo("SEAT_HELD_BY_ANOTHER_USER");

            when(lockPort.tryAcquire(eq(fid), eq("12A"), eq(uid), any())).thenReturn(true);
            when(seatRepo.findAndLockByFlightIdAndSeatNumbers(fid, List.of("12A")))
                    .thenReturn(List.of(sampleSeat(fid, "12A", CabinClass.FIRST, SeatStatus.HELD, other)));
            assertThatThrownBy(() -> uc.execute(uid, fid, List.of(pax("12A")), "BRL", null, null))
                    .isInstanceOf(ConflictException.class)
                    .extracting(ex -> ((ConflictException) ex).getCode())
                    .isEqualTo("SEAT_UNAVAILABLE");

            FlightSeat ownSeat = sampleSeat(fid, "12A", CabinClass.FIRST, SeatStatus.HELD, uid);
            when(seatRepo.findAndLockByFlightIdAndSeatNumbers(fid, List.of("12A"))).thenReturn(List.of(ownSeat));
            when(codeGen.generate()).thenReturn("SB888M");
            when(fxService.convertFromUsd(new BigDecimal("4600.00"), "BRL")).thenReturn(new BigDecimal("23690.00"));
            when(reservationRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Reservation saved = uc.execute(uid, fid, List.of(pax("12a")), "BRL", "HALAL_ARABIAN", "CHAUFFEUR_TRANSFER");

            assertThat(saved.bookingCode()).isEqualTo("SB888M");
            assertThat(saved.currency()).isEqualTo("BRL");
            assertThat(saved.status()).isEqualTo(ReservationStatus.AWAITING_PAYMENT);
            assertThat(saved.totalAmount()).isEqualByComparingTo("23690.00");
            assertThat(saved.cabinClass()).isEqualTo(CabinClass.FIRST);
            verify(seatRepo).markHeld(eq(List.of(ownSeat.inventoryId())), eq(uid), any());
        }
    }

    @Nested
    class HoldCancelPaymentAndSearchBranches {

        @Test
        void holdSeatsRollsBackAlreadyAcquiredLocksWhenSecondSeatOrDbLockFails() {
            SeatInventoryRepositoryPort seatRepo = mock(SeatInventoryRepositoryPort.class);
            SeatLockPort lockPort = mock(SeatLockPort.class);
            SeatEventBroadcaster broadcaster = new SeatEventBroadcaster();
            HoldSeatsUseCase uc = new HoldSeatsUseCase(seatRepo, lockPort, new ReservationProperties(600), broadcaster);

            UUID fid = UUID.randomUUID();
            UUID uid = UUID.randomUUID();

            assertThatThrownBy(() -> uc.execute(fid, uid, List.of(" ", "")))
                    .isInstanceOf(DomainException.class);
            assertThatThrownBy(() -> uc.execute(fid, uid, List.of("1A", "1B", "2A", "2B", "3A", "3B", "4A")))
                    .isInstanceOf(DomainException.class);

            when(lockPort.tryAcquire(eq(fid), eq("12A"), eq(uid), any())).thenReturn(true);
            when(lockPort.tryAcquire(eq(fid), eq("12B"), eq(uid), any())).thenReturn(false);

            assertThatThrownBy(() -> uc.execute(fid, uid, List.of("12b", " 12A ", "12A")))
                    .isInstanceOf(ConflictException.class);
            verify(lockPort).release(fid, "12A", uid);
            verify(lockPort, never()).release(fid, "12B", uid);

            when(lockPort.tryAcquire(eq(fid), eq("12B"), eq(uid), any())).thenReturn(true);
            when(seatRepo.findAndLockByFlightIdAndSeatNumbers(fid, List.of("12A", "12B")))
                    .thenReturn(List.of(sampleSeat(fid, "12A", CabinClass.BUSINESS, SeatStatus.AVAILABLE, null)));

            assertThatThrownBy(() -> uc.execute(fid, uid, List.of("12A", "12B")))
                    .isInstanceOf(ResourceNotFoundException.class);
            verify(lockPort).release(fid, "12B", uid);
        }

        @Test
        void cancelReservationRejectsNonOwnerAndNonCancellableStateWhileAllowingAdmin() {
            ReservationRepositoryPort resRepo = mock(ReservationRepositoryPort.class);
            SeatInventoryRepositoryPort seatRepo = mock(SeatInventoryRepositoryPort.class);
            SeatLockPort lockPort = mock(SeatLockPort.class);
            NotificationPort notif = mock(NotificationPort.class);
            CancelReservationUseCase uc = new CancelReservationUseCase(resRepo, seatRepo, lockPort, notif);

            UUID rid = UUID.randomUUID();
            UUID ownerId = UUID.randomUUID();
            UUID attackerId = UUID.randomUUID();
            UUID fid = UUID.randomUUID();
            PassengerAssignment passenger = new PassengerAssignment(
                    UUID.randomUUID(), UUID.randomUUID(), "1A", "FIRST",
                    "VIP", "PASS99", LocalDate.of(1988, 1, 1), "UAE", "vip@skybook.io"
            );
            Reservation awaiting = new Reservation(
                    rid, "SB991X", ownerId, fid, CabinClass.FIRST, ReservationStatus.AWAITING_PAYMENT,
                    new BigDecimal("4500.00"), "USD", NOW.plusSeconds(600), NOW, NOW, List.of(passenger)
            );
            Reservation alreadyExpired = new Reservation(
                    rid, "SB991X", ownerId, fid, CabinClass.FIRST, ReservationStatus.EXPIRED,
                    new BigDecimal("4500.00"), "USD", NOW.minusSeconds(60), NOW, NOW, List.of(passenger)
            );

            when(resRepo.findAndLockById(rid)).thenReturn(Optional.of(awaiting));
            assertThatThrownBy(() -> uc.execute(rid, attackerId, false))
                    .isInstanceOf(ResourceNotFoundException.class);

            when(resRepo.findById(rid)).thenReturn(Optional.of(awaiting));
            uc.execute(rid, attackerId, true);
            verify(resRepo).updateStatus(eq(rid), eq(ReservationStatus.CANCELLED), any());
            verify(seatRepo).releaseSeats(List.of(passenger.seatInventoryId()));
            verify(notif).notifyReservationCancelled(rid, "SB991X");

            when(resRepo.findAndLockById(rid)).thenReturn(Optional.of(alreadyExpired));
            assertThatThrownBy(() -> uc.execute(rid, ownerId, false))
                    .isInstanceOf(ConflictException.class)
                    .extracting(ex -> ((ConflictException) ex).getCode())
                    .isEqualTo("INVALID_RESERVATION_STATE");
        }

        @Test
        void processPaymentHandlesImmediateReplayGatewayFailureAndFlightSearchDefaults() {
            PaymentTransactionCoordinator coordinator = mock(PaymentTransactionCoordinator.class);
            PaymentGatewayPort gateway = mock(PaymentGatewayPort.class);
            SeatLockPort lockPort = mock(SeatLockPort.class);
            ProcessPaymentUseCase uc = new ProcessPaymentUseCase(coordinator, gateway, lockPort);

            UUID uid = UUID.randomUUID();
            UUID rid = UUID.randomUUID();
            UUID seatId = UUID.randomUUID();
            PaymentRecord existingSucceeded = new PaymentRecord(
                    UUID.randomUUID(), rid, "k1", new BigDecimal("1000.00"), "USD",
                    "SANDBOX", "ref-1", PaymentStatus.SUCCEEDED, null, NOW, NOW
            );

            when(coordinator.preparePendingPayment(uid, false, rid, "k1"))
                    .thenReturn(new PreparedPayment(existingSucceeded, null, null, List.of()));
            PaymentRecord replayed = uc.execute(uid, false, rid, "k1", "tok_ok", false);
            assertThat(replayed.status()).isEqualTo(PaymentStatus.SUCCEEDED);
            verify(gateway, never()).charge(any());

            PaymentRecord pending = new PaymentRecord(
                    UUID.randomUUID(), rid, "k2", new BigDecimal("1000.00"), "USD",
                    "SANDBOX", null, PaymentStatus.PENDING, null, NOW, NOW
            );
            Reservation reservation = new Reservation(
                    rid, "SB222Z", uid, UUID.randomUUID(), CabinClass.ECONOMY, ReservationStatus.AWAITING_PAYMENT,
                    new BigDecimal("1000.00"), "USD", NOW.plusSeconds(600), NOW, NOW, List.of()
            );
            when(coordinator.preparePendingPayment(uid, false, rid, "k2"))
                    .thenReturn(new PreparedPayment(null, pending, reservation, List.of(seatId)));
            when(gateway.charge(any())).thenReturn(new GatewayChargeResult(false, "SANDBOX", null, "CARD_DECLINED"));
            when(coordinator.finalizePayment(any(), any())).thenReturn(new PaymentRecord(
                    pending.id(), rid, "k2", pending.amount(), "USD",
                    "SANDBOX", null, PaymentStatus.FAILED, "CARD_DECLINED", NOW, NOW
            ));

            PaymentRecord declined = uc.execute(uid, false, rid, "k2", "tok_fail", true);
            assertThat(declined.status()).isEqualTo(PaymentStatus.FAILED);
            assertThat(declined.failureReason()).isEqualTo("CARD_DECLINED");

            FlightRepositoryPort flightRepo = mock(FlightRepositoryPort.class);
            FlightSearchService searchService = new FlightSearchService(flightRepo);
            when(flightRepo.findById(any())).thenReturn(Optional.empty());
            assertThatThrownBy(() -> searchService.getById(UUID.randomUUID()))
                    .isInstanceOf(ResourceNotFoundException.class);
            when(flightRepo.searchScheduled(any())).thenReturn(new PagedResponse<>(List.of(), 0, 20, 0L, 0));
            assertThat(searchService.search(new FlightSearchCriteria(
                    null, null, null, null, 0, null, null, null, null, null, -1, 500
            )).size()).isBetween(1, 50);
            verify(flightRepo).searchScheduled(any());
        }

        @Test
        void issueBoardingPassesShortCircuitsWhenAlreadyIssued() {
            BoardingPassRepositoryPort passRepo = mock(BoardingPassRepositoryPort.class);
            FlightRepositoryPort flightRepo = mock(FlightRepositoryPort.class);
            BoardingPassSigner signer = new BoardingPassSigner(
                    new SecurityProperties("skybook-test-secret-key-with-more-than-32-bytes-length-2026", 3600, List.of("*"))
            );
            IssueBoardingPassesUseCase uc = new IssueBoardingPassesUseCase(passRepo, flightRepo, signer);
            UUID rid = UUID.randomUUID();
            List<BoardingPass> existing = List.of(new BoardingPass(
                    UUID.randomUUID(), rid, UUID.randomUUID(), "BP-1", "SB1", "Ana",
                    "SB 215", "DXB", "LAX", NOW, "1A", "FIRST", "A12", "GROUP 1", "SIG", NOW
            ));
            when(passRepo.findByReservationId(rid)).thenReturn(existing);

            Reservation res = new Reservation(
                    rid, "SB1", UUID.randomUUID(), UUID.randomUUID(), CabinClass.FIRST,
                    ReservationStatus.CONFIRMED, BigDecimal.TEN, "USD", NOW, NOW, NOW, List.of()
            );
            assertThat(uc.issueForReservation(res)).hasSize(1);
            verify(passRepo, never()).save(any());
        }
    }
}
