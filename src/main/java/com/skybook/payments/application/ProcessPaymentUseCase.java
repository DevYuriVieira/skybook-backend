package com.skybook.payments.application;

import com.skybook.payments.application.PaymentTransactionCoordinator.PreparedPayment;
import com.skybook.payments.domain.PaymentGatewayPort;
import com.skybook.payments.domain.PaymentGatewayPort.GatewayChargeCommand;
import com.skybook.payments.domain.PaymentGatewayPort.GatewayChargeResult;
import com.skybook.payments.domain.PaymentRecord;
import com.skybook.payments.domain.PaymentStatus;
import com.skybook.seats.domain.SeatLockPort;
import com.skybook.shared.exception.DomainException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ProcessPaymentUseCase {

    private final PaymentTransactionCoordinator transactionCoordinator;
    private final PaymentGatewayPort paymentGateway;
    private final SeatLockPort seatLockPort;

    public ProcessPaymentUseCase(
            PaymentTransactionCoordinator transactionCoordinator,
            PaymentGatewayPort paymentGateway,
            SeatLockPort seatLockPort
    ) {
        this.transactionCoordinator = transactionCoordinator;
        this.paymentGateway = paymentGateway;
        this.seatLockPort = seatLockPort;
    }

    // Gateway network I/O intentionally executes outside DB transactions to keep HikariCP lock hold times minimal
    public PaymentRecord execute(
            UUID userId,
            boolean isAdmin,
            UUID reservationId,
            String idempotencyKey,
            String paymentMethodToken,
            boolean simulateFailure
    ) {
        String normalizedKey = idempotencyKey == null ? "" : idempotencyKey.trim();
        if (normalizedKey.isEmpty()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "MISSING_IDEMPOTENCY_KEY",
                    "Idempotency-Key is required for payment processing");
        }

        PreparedPayment prepared = transactionCoordinator.preparePendingPayment(
                userId, isAdmin, reservationId, normalizedKey
        );
        if (prepared.isIdempotentHit()) {
            return prepared.existingPayment();
        }

        GatewayChargeResult chargeResult = paymentGateway.charge(new GatewayChargeCommand(
                normalizedKey,
                prepared.reservation().totalAmount(),
                prepared.reservation().currency(),
                paymentMethodToken,
                simulateFailure
        ));

        PaymentRecord finalized = transactionCoordinator.finalizePayment(prepared, chargeResult);

        if (finalized.status() == PaymentStatus.SUCCEEDED) {
            var reservation = prepared.reservation();
            reservation.passengers().forEach(p ->
                    seatLockPort.release(reservation.flightId(), p.seatNumber(), reservation.userId())
            );
        }

        return finalized;
    }
}
