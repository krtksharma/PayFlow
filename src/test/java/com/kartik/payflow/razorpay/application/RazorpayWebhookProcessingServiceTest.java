package com.kartik.payflow.razorpay.application;

import tools.jackson.databind.json.JsonMapper;
import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.application.event.PaymentUpdatedEvent;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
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
        outboxEventService = mock(OutboxEventService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        service = new RazorpayWebhookProcessingService(
                signatureService,
                webhookEventRepository,
                paymentRepository,
                JsonMapper.builder().build(),
                outboxEventService,
                clock,
                eventPublisher
        );
    }







    @Test
    void shouldMovePaymentToCompletedWhenPaymentIsCaptured() {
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