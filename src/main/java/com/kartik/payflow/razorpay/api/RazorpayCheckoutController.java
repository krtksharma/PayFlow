
package com.kartik.payflow.razorpay.api;

import com.kartik.payflow.razorpay.api.dto.RazorpaySignatureVerificationRequest;
import com.kartik.payflow.razorpay.api.dto.RazorpaySignatureVerificationResponse;
import com.kartik.payflow.razorpay.application.RazorpaySignatureVerificationService;
import org.springframework.security.core.Authentication;
import java.util.UUID;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments/razorpay")
public class RazorpayCheckoutController {

    private final RazorpaySignatureVerificationService verificationService;

    public RazorpayCheckoutController(
            RazorpaySignatureVerificationService verificationService
    ) {
        this.verificationService = verificationService;
    }

    @PostMapping("/verify")
    public ResponseEntity<RazorpaySignatureVerificationResponse> verifySignature(
            @Valid @RequestBody RazorpaySignatureVerificationRequest request,
            Authentication authentication
    ) {
        UUID userId = UUID.fromString(authentication.getName());

        RazorpaySignatureVerificationResponse response =
                verificationService.verifySignature(userId, request);

        return ResponseEntity.ok(response);
    }
}
