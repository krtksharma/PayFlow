package com.kartik.payflow.payment.provider;

public record ProviderPaymentResult(
        ProviderPaymentStatus status,
        String providerReference,
        String message
) {
}