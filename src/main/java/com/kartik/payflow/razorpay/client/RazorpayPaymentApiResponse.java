package com.kartik.payflow.razorpay.client;

public record RazorpayPaymentApiResponse(
        String id,
        Long amount,
        String currency,
        String status,
        String order_id
) {
}
