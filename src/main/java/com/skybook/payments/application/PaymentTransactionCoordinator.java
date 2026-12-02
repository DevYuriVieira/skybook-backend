package com.skybook.payments.application;

import com.skybook.boardingpasses.application.IssueBoardingPassesUseCase;
import com.skybook.notifications.domain.NotificationPort;
import com.skybook.passengers.domain.PassengerAssignment;
import com.skybook.payments.domain.PaymentGatewayPort.GatewayChargeResult;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentRepositoryPort;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.reservations.domain.Reservation;
import com.skybook.reservations.domain.ReservationRepositoryPort;
import com.skybook.reservations.domain.ReservationStatus;
import com.skybook.seats.application.SeatEventBroadcaster;
import com.skybook.seats.domain.FlightSeat;
import com.skybook.seats.domain.SeatInventoryRepositoryPort;
import com.skybook.shared.exception.ConflictException;
import com.skybook.shared.exception.ResourceNotFoundException;
import com.skybook.shared.outbox.OutboxEventPublisher;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentTransactionCoordinator {

    private final ReservationRepositoryPort reservationRepository;
    private final SeatInventoryRepositoryPort seatInventoryRepository;
    private final PaymentRepositoryPort paymentRepository;
    private final IssueBoardingPassesUseCase issueBoardingPassesUseCase;
    private final NotificationPort notificationPort;
    private final Optional<OutboxEventPublisher> outboxEventPublisher;
    private final Optional<SeatEventBroadcaster> seatEventBroadcaster;

    public PaymentTransactionCoordinator(
            ReservationRepositoryPort reservationRepository,
            SeatInventoryRepositoryPort seatInventoryRepository,
            PaymentRepositoryPort paymentRepository,
            IssueBoardingPassesUseCase issueBoardingPassesUseCase,
            NotificationPort notificationPort,
            Optional<OutboxEventPublisher> outboxEventPublisher
    ) {
        this(
                reservationRepository,
                seatInventoryRepository,
                paymentRepository,
                issueBoardingPassesUseCase,
                notificationPort,
                outboxEventPublisher,
                Optional.empty()
        );
    }

    @Autowired
    public PaymentTransactionCoordinator(
            ReservationRepositoryPort reservationRepository,
            SeatInventoryRepositoryPort seatInventoryRepository,
            PaymentRepositoryPort paymentRepository,
            IssueBoardingPassesUseCase issueBoardingPassesUseCase,
            NotificationPort notificationPort,
            Optional<OutboxEventPublisher> outboxEventPublisher,
            Optional<SeatEventBroadcaster> seatEventBroadcaster
    ) {
        this.reservationRepository = reservationRepository;
        this.seatInventoryRepository = seatInventoryRepository;
        this.paymentRepository = paymentRepository;
        this.issueBoardingPassesUseCase = issueBoardingPassesUseCase;
        this.notificationPort = notificationPort;
        this.outboxEventPublisher = outboxEventPublisher;
        this.seatEventBroadcaster = seatEventBroadcaster;
    }

    @Transactional
    public PreparedPayment preparePendingPayment(
            UUID userId,
            boolean isAdmin,
            UUID reservationId,
            String idempotencyKey
    ) {
        Optional<PaymentRecord> existingPayment = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existingPayment.isPresent()) {
            PaymentRecord existing = existingPayment.get();
            if (!existing.reservationId().equals(reservationId)) {
                throw new ConflictException("IDEMPOTENCY_KEY_REUSED",
                        "Idempotency key was already used for another reservation");
            }
            return PreparedPayment.idempotentHit(existing);
        }

        Reservation reservation = reservationRepository.findAndLockById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation", reservationId));

        if (!isAdmin && !reservation.userId().equals(userId)) {
            throw new ResourceNotFoundException("Reservation", reservationId);
        }

        Instant now = Instant.now();
        if (reservation.isExpiredAt(now)) {
            reservationRepository.updateStatus(reservationId, ReservationStatus.EXPIRED, now);
            List<UUID> seatIds = reservation.passengers().stream()
                    .map(PassengerAssignment::seatInventoryId)
                    .toList();
            seatInventoryRepository.releaseSeats(seatIds);
            throw new ConflictException("RESERVATION_EXPIRED",
                    "Temporary reservation hold has expired; please select seats again");
        }

        if (reservation.status() != ReservationStatus.AWAITING_PAYMENT) {
            throw new ConflictException("INVALID_RESERVATION_STATE",
                    "Reservation in state " + reservation.status() + " cannot be paid");
        }

        List<UUID> seatInventoryIds = reservation.passengers().stream()
                .map(PassengerAssignment::seatInventoryId)
                .toList();
        List<FlightSeat> lockedSeats = seatInventoryRepository.findAndLockByIds(seatInventoryIds);

        for (FlightSeat seat : lockedSeats) {
            if (!seat.isActivelyHeldBy(reservation.userId(), now)) {
                throw new ConflictException("SEAT_HOLD_LOST",
                        "Temporary hold for seat " + seat.seatNumber() + " is no longer active");
            }
        }

        PaymentRecord pending = paymentRepository.save(new PaymentRecord(
                null,
                reservation.id(),
                idempotencyKey,
                reservation.totalAmount(),
                reservation.currency(),
                "PENDING_GATEWAY",
                null,
                PaymentStatus.PENDING,
                null,
                now,
                now
        ));

        return PreparedPayment.ready(pending, reservation, seatInventoryIds);
    }

    @Transactional
    public PaymentRecord finalizePayment(PreparedPayment prepared, GatewayChargeResult chargeResult) {
        Instant now = Instant.now();
        PaymentRecord pending = prepared.pendingPayment();
        Reservation reservation = prepared.reservation();

        PaymentRecord finalized = paymentRepository.save(new PaymentRecord(
                pending.id(),
                reservation.id(),
                pending.idempotencyKey(),
                reservation.totalAmount(),
                reservation.currency(),
                chargeResult.provider(),
                chargeResult.providerReference(),
                chargeResult.succeeded() ? PaymentStatus.SUCCEEDED : PaymentStatus.FAILED,
                chargeResult.failureReason(),
                pending.createdAt(),
                now
        ));

        if (chargeResult.succeeded()) {
            seatInventoryRepository.markBooked(prepared.seatInventoryIds());
            reservationRepository.updateStatus(reservation.id(), ReservationStatus.CONFIRMED, now);
            issueBoardingPassesUseCase.issueForReservation(reservation);
            List<String> bookedSeatNumbers = reservation.passengers().stream()
                    .map(PassengerAssignment::seatNumber)
                    .toList();
            seatEventBroadcaster.ifPresent(b -> b.publishSeatChange(reservation.flightId(), "BOOKED", bookedSeatNumbers));
            if (outboxEventPublisher.isPresent()) {
                outboxEventPublisher.get().enqueue(
                        "RESERVATION",
                        reservation.id(),
                        "RESERVATION_CONFIRMED",
                        reservation.bookingCode()
                );
            } else {
                notificationPort.notifyReservationConfirmed(reservation.id(), reservation.bookingCode());
            }
        }

        return finalized;
    }

    public record PreparedPayment(
            PaymentRecord existingPayment,
            PaymentRecord pendingPayment,
            Reservation reservation,
            List<UUID> seatInventoryIds
    ) {
        public static PreparedPayment idempotentHit(PaymentRecord existing) {
            return new PreparedPayment(existing, null, null, List.of());
        }

        public static PreparedPayment ready(
                PaymentRecord pending,
                Reservation reservation,
                List<UUID> seatInventoryIds
        ) {
            return new PreparedPayment(null, pending, reservation, seatInventoryIds);
        }

        public boolean isIdempotentHit() {
            return existingPayment != null;
        }
    }
}
