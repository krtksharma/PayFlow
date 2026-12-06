package com.kartik.payflow.payment.api.dto;

import java.math.BigDecimal;

public record PaymentRequest(
        BigDecimal amount,
        String currency
) {}