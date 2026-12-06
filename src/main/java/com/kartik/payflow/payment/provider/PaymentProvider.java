package com.kartik.payflow.payment.provider;

import com.kartik.payflow.payment.domain.Payment;

public interface PaymentProvider {

    ProviderPaymentResult processPayment(Payment payment);
}