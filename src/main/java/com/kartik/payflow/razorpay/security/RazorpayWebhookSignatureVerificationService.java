
package com.kartik.payflow.razorpay.security;

import com.kartik.payflow.razorpay.config.RazorpayProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
public class RazorpayWebhookSignatureVerificationService {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final RazorpayProperties razorpayProperties;

    public RazorpayWebhookSignatureVerificationService(
            RazorpayProperties razorpayProperties) {
        this.razorpayProperties = razorpayProperties;
    }

    public boolean isValidSignature(String rawBody, String signature) {
        if (rawBody == null || signature == null || signature.isBlank()) {
            return false;
        }

        try {
            razorpayProperties.validateWebhookSecret();

            if (!signature.matches("[a-fA-F0-9]{64}")) {
                return false;
            }

            Mac mac = Mac.getInstance(HMAC_SHA256);

            SecretKeySpec secretKey = new SecretKeySpec(
                    razorpayProperties.getWebhookSecret()
                            .getBytes(StandardCharsets.UTF_8),
                    HMAC_SHA256
            );

            mac.init(secretKey);

            byte[] expectedSignature = mac.doFinal(
                    rawBody.getBytes(StandardCharsets.UTF_8)
            );

            byte[] providedSignature = HexFormat.of().parseHex(signature);

            return MessageDigest.isEqual(
                    expectedSignature,
                    providedSignature
            );

        } catch (Exception exception) {
            return false;
        }
    }
}
