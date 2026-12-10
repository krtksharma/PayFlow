package com.kartik.payflow.payment.application;

import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.api.dto.CreatePaymentRequest;
import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.application.exception.IdempotencyKeyConflictException;
import com.kartik.payflow.payment.application.exception.InvalidPaginationRequestException;
import com.kartik.payflow.payment.application.util.RequestFingerprint;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentAttempt;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentAttemptRepository;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.payment.provider.PaymentProvider;
import com.kartik.payflow.payment.provider.ProviderException;
import com.kartik.payflow.payment.provider.ProviderPaymentResult;
import com.kartik.payflow.payment.provider.ProviderPaymentStatus;
import com.kartik.payflow.user.domain.User;
import com.kartik.payflow.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentApplicationServiceTest {

    private PaymentRepository paymentRepository;
    private PaymentAttemptRepository attemptRepository;
    private PaymentProvider paymentProvider;
    private OutboxEventService outboxEventService;
    private UserRepository userRepository;

    private PaymentProcessingService processingService;
    private PaymentService paymentService;

    private UUID userId;
    private UUID paymentId;
    private User user;
    private Payment payment;
    private PaymentAttempt attempt;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        attemptRepository = mock(PaymentAttemptRepository.class);
        paymentProvider = mock(PaymentProvider.class);
        outboxEventService = mock(OutboxEventService.class);
        userRepository = mock(UserRepository.class);

        ApplicationEventPublisher eventPublisher =
                mock(ApplicationEventPublisher.class);

        userId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        user = mock(User.class);

        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));

        payment = new Payment(
                paymentId,
                user,
                new BigDecimal("499.00"),
                "INR",
                PaymentStatus.CREATED,
                Instant.parse("2026-01-01T10:00:00Z")
        );

        attempt = new PaymentAttempt(payment, 1);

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

        paymentService = new PaymentService(
                paymentRepository,
                attemptRepository,
                Clock.fixed(
                        Instant.parse("2026-01-01T10:00:00Z"),
                        ZoneOffset.UTC
                ),
                paymentProvider,
                eventPublisher,
                outboxEventService,
                userRepository
        );

        when(paymentRepository.findByIdAndUserIdForUpdate(paymentId, userId))
                .thenReturn(Optional.of(payment));

        when(paymentRepository.findByIdForUpdate(paymentId))
                .thenReturn(Optional.of(payment));

        when(attemptRepository
                .findTopByPaymentIdOrderByAttemptNumberDesc(paymentId))
                .thenReturn(Optional.empty(), Optional.of(attempt));

        when(attemptRepository.save(any(PaymentAttempt.class)))
                .thenAnswer(invocation -> {
                    attempt = invocation.getArgument(0);
                    when(attemptRepository.findByIdAndPaymentId(
                            attempt.getId(), paymentId
                    )).thenReturn(Optional.of(attempt));
                    return attempt;
                });
    }

    @Test
    void shouldCompletePaymentWhenProviderSucceeds() {
        when(paymentProvider.processPayment(any(Payment.class)))
                .thenReturn(new ProviderPaymentResult(
                        ProviderPaymentStatus.SUCCEEDED,
                        "MOCK-123",
                        "Payment successful"
                ));

        PaymentResponse response =
                processingService.processPayment(userId, paymentId);

        assertEquals(PaymentStatus.COMPLETED, payment.getStatus());
        assertEquals("SUCCEEDED", attempt.getStatus());
        assertEquals("MOCK-123", attempt.getProviderReference());
        assertEquals(paymentId, response.id());

        verify(paymentProvider).processPayment(payment);
    }

    @Test
    void shouldMarkAttemptUnknownWhenProviderThrowsException() {
        when(paymentProvider.processPayment(any(Payment.class)))
                .thenThrow(new ProviderException("Provider unavailable"));

        assertThrows(
                ProviderException.class,
                () -> processingService.processPayment(userId, paymentId)
        );

        assertEquals(PaymentStatus.PROCESSING, payment.getStatus());
        assertEquals("UNKNOWN", attempt.getStatus());
        verify(paymentProvider).processPayment(payment);
    }

    @Test
    void shouldReturnExistingPaymentForSameIdempotencyKey() {
        String key = "order-123";

        CreatePaymentRequest request = new CreatePaymentRequest(
                new BigDecimal("499.00"),
                "INR"
        );

        String fingerprint = RequestFingerprint.payment(
                request.amount(),
                request.currency()
        );

        Payment existingPayment = new Payment(
                paymentId,
                user,
                new BigDecimal("499.00"),
                "INR",
                PaymentStatus.CREATED,
                Instant.parse("2026-01-01T10:00:00Z")
        );

        existingPayment.setIdempotencyKey(key);
        existingPayment.setRequestFingerprint(fingerprint);

        when(paymentRepository.findByUserIdAndIdempotencyKey(userId, key))
                .thenReturn(Optional.of(existingPayment));

        PaymentResponse response =
                paymentService.createPayment(userId, request, key);

        assertEquals(paymentId, response.id());

        verify(paymentRepository).insertIfIdempotencyKeyAbsent(
                any(UUID.class),
                eq(userId),
                any(BigDecimal.class),
                anyString(),
                anyString(),
                any(Instant.class),
                eq(key),
                eq(fingerprint)
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void shouldRejectSameIdempotencyKeyWithDifferentRequest() {
        String key = "order-123";

        CreatePaymentRequest request = new CreatePaymentRequest(
                new BigDecimal("599.00"),
                "INR"
        );

        Payment existingPayment = new Payment(
                paymentId,
                user,
                new BigDecimal("499.00"),
                "INR",
                PaymentStatus.CREATED,
                Instant.parse("2026-01-01T10:00:00Z")
        );

        existingPayment.setIdempotencyKey(key);
        existingPayment.setRequestFingerprint(
                RequestFingerprint.payment(
                        new BigDecimal("499.00"),
                        "INR"
                )
        );

        when(paymentRepository.findByUserIdAndIdempotencyKey(userId, key))
                .thenReturn(Optional.of(existingPayment));

        assertThrows(
                IdempotencyKeyConflictException.class,
                () -> paymentService.createPayment(userId, request, key)
        );
    }

    @Test
    void shouldRejectInvalidPaymentPagination() {
        assertThrows(
                InvalidPaginationRequestException.class,
                () -> paymentService.getPayments(userId, -1, 20)
        );

        assertThrows(
                InvalidPaginationRequestException.class,
                () -> paymentService.getPayments(userId, 0, 101)
        );

        verify(paymentRepository, never())
                .findAllByUserId(eq(userId), any());
    }
}
