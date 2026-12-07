package com.kartik.payflow.razorpay.application;

import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.razorpay.api.dto.RazorpaySignatureVerificationRequest;
import com.kartik.payflow.razorpay.config.RazorpayProperties;
import com.kartik.payflow.razorpay.application.exception.RazorpayProviderException;
import com.kartik.payflow.user.domain.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RazorpaySignatureVerificationServiceTest {

    private static final String SECRET = "test_razorpay_secret";
    private static final String ORDER_ID = "order_test123";
    private static final String PAYMENT_ID = "pay_test123";

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RazorpayProperties razorpayProperties;

    private RazorpaySignatureVerificationService service;
    private UUID userId;
    private Payment payment;

    @BeforeEach
    void setUp() {
        service = new RazorpaySignatureVerificationService(
                paymentRepository, razorpayProperties
        );

        userId = UUID.randomUUID();

        payment = new Payment(
                UUID.randomUUID(),
                mock(User.class),
                new java.math.BigDecimal("500.00"),
                "INR",
                PaymentStatus.CREATED,
                Instant.now()
        );
        payment.setRazorpayOrderId(ORDER_ID);
    }

    @Test
    void shouldAcceptValidCheckoutSignature() throws Exception {
        when(paymentRepository.findByRazorpayOrderIdAndUserId(ORDER_ID, userId))
                .thenReturn(Optional.of(payment));
        when(razorpayProperties.getKeySecret()).thenReturn(SECRET);

        String signature = sign(ORDER_ID + "|" + PAYMENT_ID);

        var response = service.verifySignature(
                userId,
                new RazorpaySignatureVerificationRequest(ORDER_ID, PAYMENT_ID, signature)
        );

        assertEquals(payment.getId().toString(), response.paymentId());
        assertEquals(ORDER_ID, response.razorpayOrderId());
        assertEquals(PAYMENT_ID, response.razorpayPaymentId());
        assertTrue(response.verified());
    }









    private static String sign(String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(
                SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"
        ));
        return HexFormat.of().formatHex(
                mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))
        );
    }
}
