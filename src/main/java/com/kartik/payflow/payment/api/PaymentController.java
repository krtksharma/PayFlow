package com.kartik.payflow.payment.api;

import com.kartik.payflow.payment.application.PaymentProcessingService;
import com.kartik.payflow.payment.api.dto.CreatePaymentRequest;
import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.api.dto.PaymentDetailResponse;
import com.kartik.payflow.payment.application.PaymentService;
import com.kartik.payflow.payment.api.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.core.Authentication;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    private final PaymentProcessingService paymentProcessingService;


    public PaymentController(
            PaymentService paymentService,
            PaymentProcessingService paymentProcessingService) {

        this.paymentService = paymentService;
        this.paymentProcessingService = paymentProcessingService;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request,
            Authentication authentication
    ) {
        UUID userId = UUID.fromString(authentication.getName());

        PaymentResponse payment =
                paymentService.createPayment(userId, request, idempotencyKey);

        URI location = URI.create("/api/payments/" + payment.id());

        return ResponseEntity.created(location).body(payment);
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentDetailResponse> getPayment(
            @PathVariable UUID paymentId,
            Authentication authentication
    ) {
        UUID userId = UUID.fromString(authentication.getName());

        return ResponseEntity.ok(
                paymentService.getPayment(userId, paymentId)
        );
    }

    @GetMapping
    public ResponseEntity<PageResponse<PaymentResponse>> getPayments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication
    ) {
        UUID userId = UUID.fromString(authentication.getName());

        return ResponseEntity.ok(
                PageResponse.from(paymentService.getPayments(userId, page, size))
        );
    }

    @PostMapping("/{paymentId}/process")
    public ResponseEntity<PaymentResponse> processPayment(
            @PathVariable UUID paymentId,
            Authentication authentication
    ) {
        UUID userId = UUID.fromString(authentication.getName());

        return ResponseEntity.ok(
                paymentProcessingService.processPayment(userId, paymentId)
        );
    }
}