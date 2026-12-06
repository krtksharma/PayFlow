package com.kartik.payflow.payment.infrastructure.provider;

import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.provider.PaymentProvider;
import com.kartik.payflow.payment.provider.ProviderException;
import com.kartik.payflow.payment.provider.ProviderPaymentResult;
import com.kartik.payflow.payment.provider.ProviderPaymentStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MockPaymentProvider implements PaymentProvider {

    private final MockPaymentOutcome outcome;

    public MockPaymentProvider(
            @Value("${payflow.mock-provider.outcome:SUCCEEDED}")
            MockPaymentOutcome outcome
    ) {
        this.outcome = outcome;
    }

    @Override
    public ProviderPaymentResult processPayment(Payment payment) {
        String providerReference = "MOCK-" + UUID.randomUUID();

        return switch (outcome) {
            case SUCCEEDED -> new ProviderPaymentResult(
                    ProviderPaymentStatus.SUCCEEDED,
                    providerReference,
                    "Payment processed successfully"
            );
            case DECLINED -> new ProviderPaymentResult(
                    ProviderPaymentStatus.DECLINED,
                    providerReference,
                    "Payment was declined by mock provider"
            );
            case ERROR -> throw new ProviderException(
                    "Simulated mock provider error"
            );
        };
    }
}
