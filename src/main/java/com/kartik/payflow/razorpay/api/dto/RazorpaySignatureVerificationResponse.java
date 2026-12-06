
package com.kartik.payflow.razorpay.api.dto;

public record RazorpaySignatureVerificationResponse(
        String paymentId,
        String razorpayOrderId,
        String razorpayPaymentId,
        boolean verified
) {
}
