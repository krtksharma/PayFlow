package com.kartik.payflow.razorpay.api;

import com.kartik.payflow.razorpay.application.RazorpayWebhookProcessingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/webhooks/razorpay")
public class RazorpayWebhookController {

    private final RazorpayWebhookProcessingService webhookProcessingService;

    public RazorpayWebhookController(
            RazorpayWebhookProcessingService webhookProcessingService) {
        this.webhookProcessingService = webhookProcessingService;
    }

    @PostMapping
    public ResponseEntity<Void> handleWebhook(
            @RequestBody String rawBody,
            @RequestHeader("X-Razorpay-Signature") String signature,
            @RequestHeader("x-razorpay-event-id") String eventId) {

        webhookProcessingService.processWebhook(
                rawBody,
                signature,
                eventId
        );

        return ResponseEntity.ok().build();
    }
}