
package com.kartik.payflow.payment.application;

import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentAttempt;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.domain.exception.InvalidPaymentTransitionException;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentAttemptRepository;
import com.kartik.payflow.payment.provider.PaymentProvider;
import com.kartik.payflow.payment.provider.ProviderException;
import com.kartik.payflow.payment.provider.ProviderPaymentResult;
import com.kartik.payflow.payment.provider.ProviderPaymentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import com.kartik.payflow.user.domain.User;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentProcessingServiceTest {

    private PaymentRepository paymentRepository;
    private PaymentAttemptRepository attemptRepository;
    private PaymentProvider paymentProvider;
    private PaymentProcessingService processingService;
    private OutboxEventService outboxEventService;

    private UUID paymentId;
    private Payment payment;
    private PaymentAttempt attempt;
    private UUID userId;
    private User user;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        attemptRepository = mock(PaymentAttemptRepository.class);
        paymentProvider = mock(PaymentProvider.class);
        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);
        outboxEventService = mock(OutboxEventService.class);

        PaymentProcessingStateService stateService =
                new PaymentProcessingStateService(
                        paymentRepository,
                        attemptRepository,
                        eventPublisher,
                        outboxEventService
                );

        processingService = new PaymentProcessingService(
                stateService,
                paymentProvider
        );

        paymentId = UUID.randomUUID();
        userId = UUID.randomUUID();
        user = mock(User.class);
        payment = new Payment(
                paymentId,
                user,
                new BigDecimal("499.00"),
                "INR",
                PaymentStatus.CREATED,
                Instant.parse("2026-01-01T10:00:00Z")
        );

        attempt = new PaymentAttempt(payment, 1);

        when(attemptRepository.findTopByPaymentIdOrderByAttemptNumberDesc(paymentId))
                .thenReturn(Optional.empty(), Optional.of(attempt));

        when(paymentRepository.findByIdAndUserId(paymentId, userId))
                .thenReturn(Optional.of(payment));

        when(paymentRepository.findByIdAndUserIdForUpdate(paymentId, userId))
                .thenReturn(Optional.of(payment));
    }

    @Test
    void successfulProviderPaymentMovesPaymentToCompleted() {
        when(paymentProvider.processPayment(any(Payment.class)))
                .thenAnswer(invocation -> {
                    Payment processingPayment = invocation.getArgument(0);
                    assertEquals(PaymentStatus.PROCESSING,
                            processingPayment.getStatus());

                    return new ProviderPaymentResult(
                            ProviderPaymentStatus.SUCCEEDED,
                            "MOCK-123",
                            "Payment successful"
                    );
                });

        PaymentResponse response =
                processingService.processPayment(userId, paymentId);

        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
        assertEquals("SUCCEEDED", attempt.getStatus());
        assertEquals("MOCK-123", attempt.getProviderReference());
        assertEquals(paymentId, response.id());

        verify(paymentProvider).processPayment(payment);
        verify(outboxEventService, times(2))
                .recordPaymentUpdated(payment);
    }






}
