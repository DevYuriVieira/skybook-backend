package com.skybook.payments.presentation;

import com.skybook.payments.application.ProcessPaymentUseCase;
import com.skybook.shared.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final ProcessPaymentUseCase processPaymentUseCase;

    public PaymentController(ProcessPaymentUseCase processPaymentUseCase) {
        this.processPaymentUseCase = processPaymentUseCase;
    }

    @PostMapping
    public PaymentResponse processPayment(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ProcessPaymentRequest request
    ) {
        boolean isAdmin = "ADMIN".equals(user.role());
        return PaymentResponse.from(processPaymentUseCase.execute(
                user.userId(),
                isAdmin,
                request.reservationId(),
                idempotencyKey,
                request.paymentMethodToken(),
                request.simulateFailure()
        ));
    }
}
