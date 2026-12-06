package com.kartik.payflow.payment.application.event;

import java.util.UUID;

public record PaymentUpdatedEvent(UUID userId, UUID paymentId) {
}