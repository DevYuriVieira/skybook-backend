package com.skybook.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.skybook.aircraft.domain.Aircraft;
import com.skybook.aircraft.domain.CabinClass;
import com.skybook.airlines.domain.Airline;
import com.skybook.airports.domain.Airport;
import com.skybook.boardingpasses.domain.BoardingPass;
import com.skybook.currency.domain.FxRate;
import com.skybook.flights.domain.FlightInfo;
import com.skybook.flights.domain.FlightStatus;
import com.skybook.notifications.infrastructure.LoggingNotificationAdapter;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.outbox.OutboxEventJpaEntity;
import com.skybook.shared.outbox.OutboxEventPublisher;
import com.skybook.shared.outbox.SpringDataOutboxRepository;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class AllDomainModelsWhiteBoxTest {

    private static final Instant T0 = Instant.parse("2026-11-22T12:00:00Z");

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "AWAITING_PAYMENT, 2026-11-22T11:59:59Z, true",
            "AWAITING_PAYMENT, 2026-11-22T12:00:00Z, true",
            "AWAITING_PAYMENT, 2026-11-22T12:00:01Z, false",
            "AWAITING_PAYMENT, NULL, false",
            "PENDING_PASSENGERS, 2026-11-22T11:59:59Z, false",
            "CONFIRMED, 2026-11-22T11:59:59Z, false",
            "EXPIRED, 2026-11-22T11:59:59Z, false",
            "CANCELLED, 2026-11-22T11:59:59Z, false"
    })
    void evaluatesReservationExpirationMatrixAcrossStatusesAndBoundaryInstants(
            ReservationStatus status,
            Instant expiresAt,
            boolean expectedExpired
    ) {
        Reservation reservation = new Reservation(
                UUID.randomUUID(), "SB9X2K", UUID.randomUUID(), UUID.randomUUID(),
                CabinClass.BUSINESS, status, new BigDecimal("2600.00"), "USD",
                expiresAt, T0.minusSeconds(600), T0.minusSeconds(600), List.of()
        );

        assertThat(reservation.isExpiredAt(T0)).isEqualTo(expectedExpired);
        assertThat(reservation.mealPreference()).isEqualTo("SEASONAL_TASTING");
        assertThat(reservation.groundPrivilege()).isEqualTo("LOUNGE_ACCESS");
    }

    @ParameterizedTest
    @CsvSource({
            "PENDING_PASSENGERS, false",
            "AWAITING_PAYMENT, true",
            "CONFIRMED, true",
            "EXPIRED, false",
            "CANCELLED, false"
    })
    void evaluatesCanBeCancelledAcrossEveryStatus(ReservationStatus status, boolean expectedCancellable) {
        Reservation reservation = new Reservation(
                UUID.randomUUID(), "SB4M1N", UUID.randomUUID(), UUID.randomUUID(),
                CabinClass.FIRST, status, new BigDecimal("4500.00"), "USD",
                "CHEF_OMAKASE", "CHAUFFEUR_TRANSFER",
                T0.plusSeconds(600), T0, T0, List.of()
        );

        assertThat(reservation.canBeCancelled()).isEqualTo(expectedCancellable);
    }

    @Test
    void checksSeatHoldBoundaryWhenHoldExpiresExactlyAtCurrentInstant() {
        UUID owner = UUID.randomUUID();
        FlightSeat expiresNow = new FlightSeat(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "1A",
                CabinClass.FIRST, 1, "A", 0.0, 0.0, 0.0, BigDecimal.ZERO,
                List.of("SUITE"), List.of(), SeatStatus.HELD, owner, T0, 1L
        );

        assertThat(expiresNow.effectiveStatus(T0)).isEqualTo(SeatStatus.AVAILABLE);
        assertThat(expiresNow.isActivelyHeldBy(owner, T0)).isFalse();
        assertThat(expiresNow.canBeHeldBy(UUID.randomUUID(), T0)).isTrue();
        assertThat(expiresNow.effectiveStatus(T0.minusSeconds(1))).isEqualTo(SeatStatus.HELD);
        assertThat(expiresNow.isActivelyHeldBy(owner, T0.minusSeconds(1))).isTrue();
    }

    @Test
    void exercisesValueObjectsUserProfileUpdateNotificationAndOutboxPublisher() {
        UUID uid = UUID.randomUUID();
        UserAccount initial = new UserAccount(uid, "guest@skybook.io", "hash", "Guest", "+111", UserRole.CUSTOMER, true, T0, T0);
        UserAccount updated = initial.withProfile("Captain Guest", "+551199999999", T0.plusSeconds(60));
        assertThat(updated.id()).isEqualTo(uid);
        assertThat(updated.fullName()).isEqualTo("Captain Guest");
        assertThat(updated.phone()).isEqualTo("+551199999999");
        assertThat(initial.fullName()).isEqualTo("Guest");

        FxRate fx = new FxRate("BRL", new BigDecimal("5.150000"), T0);
        Airport dxb = new Airport("DXB", "Dubai Intl", "Dubai", "UAE", "Asia/Dubai");
        Airport akl = new Airport("AKL", "Auckland", "Auckland", "New Zealand", "Pacific/Auckland");
        Airline airline = new Airline(UUID.randomUUID(), "EK", "Emirates", "UAE");
        Aircraft aircraft = new Aircraft(UUID.randomUUID(), "A380-800", "Airbus", 64, true);
        FlightInfo info = new FlightInfo(
                UUID.randomUUID(), "SB 400", airline, aircraft, dxb, akl,
                T0, T0.plusSeconds(50000), 833, 0, new BigDecimal("1200.00"),
                "USD", FlightStatus.SCHEDULED, "B09", 40L
        );
        PassengerAssignment pax = new PassengerAssignment(
                UUID.randomUUID(), UUID.randomUUID(), "1A", "FIRST",
                "Captain Guest", "BR998877", LocalDate.of(1990, 5, 1), "BRA", "guest@skybook.io"
        );
        PaymentRecord pay = new PaymentRecord(
                UUID.randomUUID(), UUID.randomUUID(), "idem-1", new BigDecimal("5400.00"),
                "USD", "SANDBOX", "ref-1", PaymentStatus.SUCCEEDED, null, T0, T0
        );
        BoardingPass pass = new BoardingPass(
                UUID.randomUUID(), pay.reservationId(), pax.id(), "BP-SB400-1A",
                "SB9X2K", pax.fullName(), info.flightNumber(), "DXB", "AKL",
                T0, "1A", "FIRST", "B09", "GROUP 1", "SKYBOOK-V2|...", T0
        );

        assertThat(fx.rateFromUsd()).isEqualByComparingTo("5.150000");
        assertThat(info.priceForCabin(CabinClass.FIRST)).isEqualByComparingTo("5400.00");
        assertThat(pass.boardingGroup()).isEqualTo("GROUP 1");

        LoggingNotificationAdapter notifications = new LoggingNotificationAdapter();
        notifications.notifyReservationConfirmed(pay.reservationId(), "SB9X2K");
        notifications.notifyReservationCancelled(pay.reservationId(), "SB9X2K");

        SpringDataOutboxRepository outboxRepo = mock(SpringDataOutboxRepository.class);
        OutboxEventPublisher publisher = new OutboxEventPublisher(outboxRepo);
        publisher.enqueue("RESERVATION", pay.reservationId(), "RESERVATION_CONFIRMED", "{\"code\":\"SB9X2K\"}");

        ArgumentCaptor<OutboxEventJpaEntity> captor = ArgumentCaptor.forClass(OutboxEventJpaEntity.class);
        verify(outboxRepo).save(any(OutboxEventJpaEntity.class));
        verify(outboxRepo).save(captor.capture());
        assertThat(captor.getValue().getAggregateType()).isEqualTo("RESERVATION");
        assertThat(captor.getValue().getStatus()).isEqualTo("PENDING");
    }
}
