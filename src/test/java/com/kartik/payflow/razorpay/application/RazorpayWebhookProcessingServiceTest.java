package com.kartik.payflow.razorpay.application;

import tools.jackson.databind.json.JsonMapper;
import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.application.event.PaymentUpdatedEvent;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.domain.PaymentAttempt;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentAttemptRepository;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.user.domain.User;
import com.kartik.payflow.razorpay.application.RazorpayWebhookProcessingService;
import com.kartik.payflow.razorpay.infrastructure.persistence.RazorpayWebhookEventRepository;
import com.kartik.payflow.razorpay.security.RazorpayWebhookSignatureVerificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RazorpayWebhookProcessingServiceTest {

    private RazorpayWebhookSignatureVerificationService signatureService;
    private RazorpayWebhookEventRepository webhookEventRepository;
    private PaymentRepository paymentRepository;
    private PaymentAttemptRepository attemptRepository;
    private OutboxEventService outboxEventService;
    private ApplicationEventPublisher eventPublisher;
    private RazorpayWebhookProcessingService service;

    private final Clock clock = Clock.fixed(
            Instant.parse("2026-11-03T12:00:00Z"),
            ZoneOffset.UTC
    );

    @BeforeEach
    void setUp() {
        signatureService =
                mock(RazorpayWebhookSignatureVerificationService.class);
        webhookEventRepository = mock(RazorpayWebhookEventRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        attemptRepository = mock(PaymentAttemptRepository.class);
        outboxEventService = mock(OutboxEventService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        service = new RazorpayWebhookProcessingService(
                signatureService,
                webhookEventRepository,
                paymentRepository,
                attemptRepository,
                JsonMapper.builder().build(),
                outboxEventService,
                clock,
                eventPublisher
        );
    }







    @Test
    void shouldMarkPaymentCompletedWhenRazorpayConfirmsCapture() {
        String body = """
                {
                  "event": "payment.captured",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "pay_456",
                        "order_id": "order_456",
                        "amount": 50000,
                        "currency": "INR"
                      }
                    }
                  }
                }
                """;

        Payment payment = createPayment(PaymentStatus.PROCESSING);

        when(signatureService.isValidSignature(body, "valid-signature"))
                .thenReturn(true);
        when(webhookEventRepository.insertIfEventAbsent(
                any(UUID.class), anyString(), anyString(),
                anyString(), anyString(), any(Instant.class), any(Instant.class)
        )).thenReturn(1);
        when(paymentRepository.findByRazorpayOrderId("order_456"))
                .thenReturn(Optional.of(payment));
        when(paymentRepository.findByIdForUpdate(payment.getId()))
                .thenReturn(Optional.of(payment));

        service.processWebhook(body, "valid-signature", "event-3");

        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());

        verify(webhookEventRepository).updateProcessingStatus(
                eq("event-3"),
                eq("PROCESSED"),
                any(Instant.class)
        );

        verify(outboxEventService).recordPaymentUpdated(payment);

        verify(eventPublisher).publishEvent(
                new PaymentUpdatedEvent(payment.getUser().getId(), payment.getId())
        );
    }

















    @Test
    void shouldIgnoreDelayedFailureAfterSuccessfulPayment() {
        String body = """
                {"event":"payment.failed","payload":{"payment":{"entity":{
                  "id":"pay_captured_1","order_id":"order_456","amount":50000,
                  "currency":"INR","error_description":"Delayed failure event"}}}}
                """;

        Payment payment = createPayment(PaymentStatus.COMPLETED);
        PaymentAttempt successfulAttempt = new PaymentAttempt(payment, 1);
        successfulAttempt.complete("SUCCEEDED", "pay_captured_1", "Payment captured");

        when(signatureService.isValidSignature(body, "valid-signature")).thenReturn(true);
        when(webhookEventRepository.insertIfEventAbsent(
                any(UUID.class), anyString(), anyString(), anyString(), anyString(),
                any(Instant.class), any(Instant.class))).thenReturn(1);
        when(paymentRepository.findByRazorpayOrderId("order_456"))
                .thenReturn(Optional.of(payment));
        when(paymentRepository.findByIdForUpdate(payment.getId()))
                .thenReturn(Optional.of(payment));
        when(attemptRepository.findByPaymentIdAndProviderReference(
                payment.getId(), "pay_captured_1"))
                .thenReturn(Optional.of(successfulAttempt));

        service.processWebhook(body, "valid-signature", "event-delayed-failure");

        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
        assertEquals("SUCCEEDED", successfulAttempt.getStatus());
        assertEquals("pay_captured_1", successfulAttempt.getProviderReference());

        verify(attemptRepository, never()).save(any(PaymentAttempt.class));
        verify(webhookEventRepository).updateProcessingStatus(
                eq("event-delayed-failure"), eq("IGNORED"), any(Instant.class));
        verifyNoInteractions(outboxEventService);
    }




    private Payment createPayment(PaymentStatus status) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(UUID.randomUUID());

        return new Payment(
                UUID.randomUUID(),
                user,
                new BigDecimal("500.00"),
                "INR",
                status,
                Instant.now(clock)
        );
    }
}