
package com.kartik.payflow.razorpay.application;

import com.kartik.payflow.razorpay.config.RazorpayProperties;
import com.kartik.payflow.razorpay.api.dto.RazorpayOrderCheckoutResponse;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.payment.domain.PaymentStatus;
import com.kartik.payflow.payment.domain.exception.InvalidPaymentTransitionException;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;
import com.kartik.payflow.razorpay.application.exception.RazorpayProviderException;
import com.kartik.payflow.user.domain.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@ExtendWith(MockitoExtension.class)
class RazorpayOrderServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RazorpayProperties razorpayProperties;

    private MockRestServiceServer mockServer;
    private RazorpayOrderService razorpayOrderService;

    private UUID paymentId;
    private UUID userId;

    private User user;
    private Payment payment;

    private static final String KEY_ID = "rzp_test_example";
    private static final String KEY_SECRET = "test_secret";

    @BeforeEach
    void setUp() {
        paymentId = UUID.randomUUID();
        userId = UUID.randomUUID();

        user = mock(User.class);

        payment = new Payment(
                paymentId,
                user,
                new BigDecimal("500.00"),
                "INR",
                PaymentStatus.CREATED,
                Instant.now()
        );

        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://api.razorpay.com/v1");

        mockServer = MockRestServiceServer.bindTo(builder).build();

        RestClient restClient = builder.build();

        razorpayOrderService = new RazorpayOrderService(
                paymentRepository,
                restClient,
                razorpayProperties
        );
    }

    @Test
    void shouldCreateRazorpayOrderSuccessfully() {

        when(paymentRepository.findByIdAndUserIdForUpdate(paymentId, userId))
                .thenReturn(Optional.of(payment));

        when(razorpayProperties.getKeyId()).thenReturn(KEY_ID);
        when(razorpayProperties.getKeySecret()).thenReturn(KEY_SECRET);

        String auth = "Basic " + Base64.getEncoder()
                .encodeToString(
                        (KEY_ID + ":" + KEY_SECRET)
                                .getBytes(StandardCharsets.UTF_8)
                );

        mockServer.expect(requestTo(
                        "https://api.razorpay.com/v1/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", auth))
                .andExpect(content().json("""
                        {
                          "amount": 50000,
                          "currency": "INR",
                          "receipt": "%s"
                        }
                        """.formatted(paymentId)))
                .andRespond(withSuccess("""
                        {
                          "id": "order_test123",
                          "amount": 50000,
                          "currency": "INR",
                          "receipt": "%s",
                          "status": "created"
                        }
                        """.formatted(paymentId),
                        MediaType.APPLICATION_JSON));

        RazorpayOrderCheckoutResponse response =
                razorpayOrderService.createOrder(userId, paymentId);

        assertEquals(paymentId.toString(), response.paymentId());
        assertEquals("order_test123", response.razorpayOrderId());
        assertEquals(KEY_ID, response.razorpayKeyId());
        assertEquals(50000L, response.amount());
        assertEquals("INR", response.currency());
        assertFalse(response.reused());

        assertEquals("order_test123", payment.getRazorpayOrderId());

        verify(paymentRepository).save(payment);

        mockServer.verify();
    }











































}
