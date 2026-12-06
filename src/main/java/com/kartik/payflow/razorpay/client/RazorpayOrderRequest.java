package com.kartik.payflow.razorpay.client;

public record RazorpayOrderRequest(
        long amount,
        String currency,
        String receipt
) {
}