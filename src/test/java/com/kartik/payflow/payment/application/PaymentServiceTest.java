
package com.kartik.payflow.payment.application;

import com.kartik.payflow.messaging.outbox.OutboxEventService;
import com.kartik.payflow.payment.api.dto.CreatePaymentRequest;
import com.kartik.payflow.payment.api.dto.PaymentResponse;
import com.kartik.payflow.payment.application.exception.IdempotencyKeyConflictException;
import com.kartik.payflow.payment.application.util.RequestFingerprint;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.payment.provider.PaymentProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import com.kartik.payflow.user.domain.User;
import com.kartik.payflow.user.infrastructure.persistence.UserRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentProvider paymentProvider;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private OutboxEventService outboxEventService;

    @Mock
    private UserRepository userRepository;

    private UUID userId;
    private User user;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        user = mock(User.class);

        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));

        Clock clock = Clock.fixed(
                Instant.parse("2026-01-01T10:00:00Z"),
                ZoneOffset.UTC
        );

        paymentService = new PaymentService(
                paymentRepository,
                clock,
                paymentProvider,
                eventPublisher,
                outboxEventService,
                userRepository
        );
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

        UUID paymentId = UUID.randomUUID();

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

        PaymentResponse response = paymentService.createPayment(
                userId,
                request,
                key
        );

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


}
