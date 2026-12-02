package com.skybook.payments.infrastructure;

import com.skybook.payments.domain.PaymentGatewayPort;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class SandboxPaymentGatewayAdapter implements PaymentGatewayPort {

    public static final String PROVIDER_NAME = "SKYBOOK_SANDBOX";

    @Override
    public GatewayChargeResult charge(GatewayChargeCommand command) {
        if (command.simulateFailure() || "tok_decline".equalsIgnoreCase(command.paymentMethodToken())) {
            return new GatewayChargeResult(
                    false,
                    PROVIDER_NAME,
                    "sbx_declined_" + UUID.randomUUID().toString().substring(0, 8),
                    "Payment declined by sandbox gateway"
            );
        }

        return new GatewayChargeResult(
                true,
                PROVIDER_NAME,
                "sbx_ch_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16),
                null
        );
    }
}
