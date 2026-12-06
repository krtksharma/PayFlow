package com.kartik.payflow.razorpay.api;

import com.kartik.payflow.razorpay.api.dto.RazorpayOrderCheckoutResponse;
import com.kartik.payflow.razorpay.application.RazorpayOrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;
import java.util.UUID;

@RestController
public class RazorpayOrderController {

    private final RazorpayOrderService razorpayOrderService;

    public RazorpayOrderController(RazorpayOrderService razorpayOrderService) {
        this.razorpayOrderService = razorpayOrderService;
    }

    @PostMapping("/api/payments/{paymentId}/razorpay-order")
    public ResponseEntity<RazorpayOrderCheckoutResponse> createRazorpayOrder(
            @PathVariable UUID paymentId,
            Authentication authentication
    ) {
        UUID userId = UUID.fromString(authentication.getName());

        return ResponseEntity.ok(
                razorpayOrderService.createOrder(userId, paymentId)
        );
    }
}
