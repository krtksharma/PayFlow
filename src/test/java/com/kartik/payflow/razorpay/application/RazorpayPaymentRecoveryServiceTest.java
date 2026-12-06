package com.kartik.payflow.razorpay.application;

import com.kartik.payflow.payment.application.PaymentProcessingStateService;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.razorpay.application.exception.RazorpayProviderException;
import com.kartik.payflow.razorpay.client.RazorpayOrderPaymentsApiResponse;
import com.kartik.payflow.razorpay.client.RazorpayPaymentApiResponse;
import com.kartik.payflow.user.domain.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RazorpayPaymentRecoveryServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RazorpayOrderService razorpayOrderService;

    @Mock
    private PaymentProcessingStateService stateService;

    private RazorpayPaymentRecoveryService recoveryService;
    private UUID paymentId;

    @BeforeEach
    void setUp() {
        paymentId = UUID.randomUUID();

        Payment payment = new Payment(
                paymentId,
                mock(User.class),
                new BigDecimal("500.00"),
                "INR",
                PaymentStatus.PROCESSING,
                Instant.now().minus(Duration.ofMinutes(15))
        );

        payment.setRazorpayOrderId("order_test123");

        recoveryService = new RazorpayPaymentRecoveryService(
                paymentRepository,
                razorpayOrderService,
                stateService,
                Duration.ofMinutes(10)
        );

        Page<Payment> page = new PageImpl<>(
                List.of(payment),
                PageRequest.of(0, 50),
                1
        );

        when(paymentRepository.findByStatusAndProcessingStartedAtBefore(
                eq(PaymentStatus.PROCESSING),
                any(Instant.class),
                any(PageRequest.class)
        )).thenReturn(page);
    }

    @Test
    void shouldCompletePaymentWhenMatchingRazorpayPaymentIsCaptured() {
        when(razorpayOrderService.fetchOrderPayments("order_test123"))
                .thenReturn(new RazorpayOrderPaymentsApiResponse(
                        "collection", 1,
                        List.of(new RazorpayPaymentApiResponse(
                                "pay_test123", 50000L, "INR",
                                "captured", "order_test123"
                        ))
                ));

        when(stateService.markRazorpayPaymentCaptured(
                paymentId, "order_test123"
        )).thenReturn(true);

        recoveryService.recoverStalePayments();

        verify(stateService).markRazorpayPaymentCaptured(
                paymentId, "order_test123"
        );
    }








}
