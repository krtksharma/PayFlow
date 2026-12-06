package com.kartik.payflow.razorpay.client;

public record RazorpayOrderApiResponse(
        String id,
        Long amount,
        String currency,
        String receipt,
        String status
) {
}