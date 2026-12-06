package com.kartik.payflow.razorpay.api.dto;

public record RazorpayOrderCheckoutResponse(
        String paymentId,
        String razorpayOrderId,
        String razorpayKeyId,
        long amount,
        String currency,
        String orderStatus,
        boolean reused
) {
}