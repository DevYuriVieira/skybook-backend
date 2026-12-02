package com.skybook.payments.domain;

import java.math.BigDecimal;

public interface PaymentGatewayPort {

    GatewayChargeResult charge(GatewayChargeCommand command);

    record GatewayChargeCommand(
            String idempotencyKey,
            BigDecimal amount,
            String currency,
            String paymentMethodToken,
            boolean simulateFailure
    ) {
    }

    record GatewayChargeResult(
            boolean succeeded,
            String provider,
            String providerReference,
            String failureReason
    ) {
    }
}
