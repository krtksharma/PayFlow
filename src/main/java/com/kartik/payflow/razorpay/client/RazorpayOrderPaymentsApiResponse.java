package com.kartik.payflow.razorpay.client;

import java.util.List;

public record RazorpayOrderPaymentsApiResponse(
        String entity,
        Integer count,
        List<RazorpayPaymentApiResponse> items
) {
}
