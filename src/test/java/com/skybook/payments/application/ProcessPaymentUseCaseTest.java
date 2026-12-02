package com.skybook.payments.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skybook.aircraft.domain.CabinClass;
import com.skybook.boardingpasses.application.IssueBoardingPassesUseCase;
import com.skybook.notifications.domain.NotificationPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.domain.PaymentGatewayPort;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentRepositoryPort;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.payments.infrastructure.SandboxPaymentGatewayAdapter;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.seats.domain.SeatStatus;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.outbox.OutboxEventPublisher;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProcessPaymentUseCaseTest {

    private ReservationRepositoryPort reservationRepository;
    private SeatInventoryRepositoryPort seatRepository;
    private SeatLockPort seatLockPort;
    private PaymentRepositoryPort paymentRepository;
    private PaymentGatewayPort paymentGateway;
    private IssueBoardingPassesUseCase issueBoardingPassesUseCase;
    private NotificationPort notificationPort;
    private OutboxEventPublisher outboxEventPublisher;
    private ProcessPaymentUseCase useCase;

    @BeforeEach
    void setUp() {
        reservationRepository = mock(ReservationRepositoryPort.class);
        seatRepository = mock(SeatInventoryRepositoryPort.class);
        seatLockPort = mock(SeatLockPort.class);
        paymentRepository = mock(PaymentRepositoryPort.class);
        paymentGateway = new SandboxPaymentGatewayAdapter();
        issueBoardingPassesUseCase = mock(IssueBoardingPassesUseCase.class);
        notificationPort = mock(NotificationPort.class);
        outboxEventPublisher = mock(OutboxEventPublisher.class);

        PaymentTransactionCoordinator coordinator = new PaymentTransactionCoordinator(
                reservationRepository,
                seatRepository,
                paymentRepository,
                issueBoardingPassesUseCase,
                notificationPort,
                Optional.of(outboxEventPublisher)
        );

        useCase = new ProcessPaymentUseCase(coordinator, paymentGateway, seatLockPort);
    }

    @Test
    void shouldReturnExistingPaymentIdempotentlyWithoutRecharging() {
        UUID userId = UUID.randomUUID();
        UUID reservationId = UUID.randomUUID();
        PaymentRecord existing = new PaymentRecord(
                UUID.randomUUID(), reservationId, "idem-123", new BigDecimal("1870.00"), "USD",
                "SKYBOOK_SANDBOX", "sbx_ch_1", PaymentStatus.SUCCEEDED, null, Instant.now(), Instant.now()
        );
        when(paymentRepository.findByIdempotencyKey("idem-123")).thenReturn(Optional.of(existing));

        PaymentRecord result = useCase.execute(userId, false, reservationId, "idem-123", "tok_visa", false);

        assertThat(result).isEqualTo(existing);
        verify(reservationRepository, never()).findAndLockById(any());
    }

    @Test
    void shouldExecuteThreePhaseSagaConfirmBookIssueAndEnqueueOutboxOnSuccess() {
        UUID userId = UUID.randomUUID();
        UUID flightId = UUID.randomUUID();
        UUID reservationId = UUID.randomUUID();
        UUID seatInvId = UUID.randomUUID();

        Reservation reservation = buildReservation(
                reservationId, userId, flightId, seatInvId, Instant.now().plusSeconds(300)
        );
        FlightSeat heldSeat = new FlightSeat(
                seatInvId, flightId, UUID.randomUUID(), "12A", CabinClass.PREMIUM_ECONOMY,
                12, "A", -2.35, 0, 4.9, new BigDecimal("420.00"),
                List.of("WINDOW"), List.of(), SeatStatus.HELD, userId, Instant.now().plusSeconds(300), 1L
        );

        when(paymentRepository.findByIdempotencyKey("idem-ok")).thenReturn(Optional.empty());
        when(reservationRepository.findAndLockById(reservationId)).thenReturn(Optional.of(reservation));
        when(seatRepository.findAndLockByIds(List.of(seatInvId))).thenReturn(List.of(heldSeat));
        when(paymentRepository.save(any())).thenAnswer(inv -> {
            PaymentRecord rec = inv.getArgument(0);
            UUID id = rec.id() == null ? UUID.randomUUID() : rec.id();
            return new PaymentRecord(
                    id, rec.reservationId(), rec.idempotencyKey(), rec.amount(), rec.currency(),
                    rec.provider(), rec.providerReference(), rec.status(), rec.failureReason(),
                    rec.createdAt(), rec.updatedAt()
            );
        });

        PaymentRecord payment = useCase.execute(userId, false, reservationId, "idem-ok", "tok_visa", false);

        assertThat(payment.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(paymentRepository, times(2)).save(any());
        verify(seatRepository).markBooked(List.of(seatInvId));
        verify(reservationRepository).updateStatus(eq(reservationId), eq(ReservationStatus.CONFIRMED), any());
        verify(issueBoardingPassesUseCase).issueForReservation(reservation);
        verify(outboxEventPublisher).enqueue("RESERVATION", reservationId, "RESERVATION_CONFIRMED", "SB1234");
        verify(seatLockPort).release(flightId, "12A", userId);
    }

    @Test
    void shouldRecordFailureWithoutConfirmingWhenSandboxDeclines() {
        UUID userId = UUID.randomUUID();
        UUID flightId = UUID.randomUUID();
        UUID reservationId = UUID.randomUUID();
        UUID seatInvId = UUID.randomUUID();

        Reservation reservation = buildReservation(
                reservationId, userId, flightId, seatInvId, Instant.now().plusSeconds(300)
        );
        FlightSeat heldSeat = new FlightSeat(
                seatInvId, flightId, UUID.randomUUID(), "12A", CabinClass.PREMIUM_ECONOMY,
                12, "A", -2.35, 0, 4.9, new BigDecimal("420.00"),
                List.of("WINDOW"), List.of(), SeatStatus.HELD, userId, Instant.now().plusSeconds(300), 1L
        );

        when(paymentRepository.findByIdempotencyKey("idem-fail")).thenReturn(Optional.empty());
        when(reservationRepository.findAndLockById(reservationId)).thenReturn(Optional.of(reservation));
        when(seatRepository.findAndLockByIds(List.of(seatInvId))).thenReturn(List.of(heldSeat));
        when(paymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PaymentRecord payment = useCase.execute(userId, false, reservationId, "idem-fail", "tok_decline", true);

        assertThat(payment.status()).isEqualTo(PaymentStatus.FAILED);
        verify(seatRepository, never()).markBooked(any());
        verify(issueBoardingPassesUseCase, never()).issueForReservation(any());
        verify(outboxEventPublisher, never()).enqueue(any(), any(), any(), any());
    }

    @Test
    void shouldRejectExpiredReservationAndReleaseSeats() {
        UUID userId = UUID.randomUUID();
        UUID flightId = UUID.randomUUID();
        UUID reservationId = UUID.randomUUID();
        UUID seatInvId = UUID.randomUUID();

        Reservation expired = buildReservation(
                reservationId, userId, flightId, seatInvId, Instant.now().minusSeconds(10)
        );

        when(paymentRepository.findByIdempotencyKey("idem-exp")).thenReturn(Optional.empty());
        when(reservationRepository.findAndLockById(reservationId)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> useCase.execute(userId, false, reservationId, "idem-exp", "tok_visa", false))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");

        verify(reservationRepository).updateStatus(eq(reservationId), eq(ReservationStatus.EXPIRED), any());
        verify(seatRepository).releaseSeats(List.of(seatInvId));
    }

    private Reservation buildReservation(
            UUID reservationId, UUID userId, UUID flightId, UUID seatInvId, Instant expiresAt
    ) {
        return new Reservation(
                reservationId, "SB1234", userId, flightId, CabinClass.PREMIUM_ECONOMY,
                ReservationStatus.AWAITING_PAYMENT, new BigDecimal("1870.00"), "USD",
                expiresAt, Instant.now(), Instant.now(),
                List.of(new PassengerAssignment(
                        UUID.randomUUID(), seatInvId, "12A", "PREMIUM_ECONOMY",
                        "Yuri Silva", "BR123456", LocalDate.of(1996, 5, 10), "Brazilian", "yuri@skybook.io"
                ))
        );
    }
}
