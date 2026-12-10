package com.kartik.payflow.payment.api.dto;

import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentAttempt;
import com.kartik.payflow.payment.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaymentDetailResponse(
        UUID id,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant createdAt,
        List<PaymentAttemptResponse> attempts
) {
    public static PaymentDetailResponse from(
            Payment payment,
            List<PaymentAttempt> attempts
    ) {
        return new PaymentDetailResponse(
                payment.getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getCreatedAt(),
                attempts.stream()
                        .map(PaymentAttemptResponse::from)
                        .toList()
        );
    }
}
