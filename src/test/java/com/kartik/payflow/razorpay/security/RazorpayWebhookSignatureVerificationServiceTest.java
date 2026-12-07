package com.kartik.payflow.razorpay.security;

import com.kartik.payflow.razorpay.config.RazorpayProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RazorpayWebhookSignatureVerificationServiceTest {

    private static final String SECRET = "test_webhook_secret";
    private static final String BODY = "{\"event\":\"payment.captured\"}";

    @Mock
    private RazorpayProperties razorpayProperties;

    private RazorpayWebhookSignatureVerificationService service;

    @BeforeEach
    void setUp() {
        service = new RazorpayWebhookSignatureVerificationService(
                razorpayProperties
        );
    }

    @Test
    void shouldAcceptValidWebhookSignature() throws Exception {
        when(razorpayProperties.getWebhookSecret()).thenReturn(SECRET);

        String signature = sign(BODY);

        assertTrue(service.isValidSignature(BODY, signature));
        verify(razorpayProperties).validateWebhookSecret();
    }









    private static String sign(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(
                SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"
        ));
        return HexFormat.of().formatHex(
                mac.doFinal(body.getBytes(StandardCharsets.UTF_8))
        );
    }
}
