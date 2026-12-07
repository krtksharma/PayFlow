package com.kartik.payflow.payment.application;

import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.provider.PaymentProvider;
import com.kartik.payflow.payment.provider.ProviderException;
import com.kartik.payflow.payment.provider.ProviderPaymentResult;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PaymentProcessingService {

    private final PaymentProcessingStateService stateService;
    private final PaymentProvider paymentProvider;

    public PaymentProcessingService(
            PaymentProcessingStateService stateService,
            PaymentProvider paymentProvider) {
        this.stateService = stateService;
        this.paymentProvider = paymentProvider;
    }

    public PaymentResponse processPayment(UUID userId, UUID paymentId) {
        PaymentProcessingStateService.ProcessingContext context =
                stateService.markAsProcessing(userId, paymentId);

        ProviderPaymentResult result;

        try {
            result = paymentProvider.processPayment(context.payment());
        } catch (ProviderException exception) {
            stateService.markAttemptUnknown(
                    paymentId, context.attemptId(), exception.getMessage()
            );
            throw exception;
        }

        return stateService.markProviderResult(
                userId, paymentId, context.attemptId(), result
        );
    }
}
