package com.kartik.payflow.payment.api.dto;

import com.kartik.payflow.payment.domain.PaymentAttempt;

import java.time.Instant;

public record PaymentAttemptResponse(
        Integer attemptNumber,
        String status,
        String providerReference,
        String message,
        Instant createdAt,
        Instant completedAt
) {
    public static PaymentAttemptResponse from(PaymentAttempt attempt) {
        return new PaymentAttemptResponse(
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                attempt.getProviderReference(),
                attempt.getMessage(),
                attempt.getCreatedAt(),
                attempt.getCompletedAt()
        );
    }
}
