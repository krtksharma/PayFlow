
package com.kartik.payflow.razorpay.application;

import com.kartik.payflow.razorpay.config.RazorpayProperties;
import com.kartik.payflow.razorpay.api.dto.RazorpaySignatureVerificationRequest;
import com.kartik.payflow.razorpay.api.dto.RazorpaySignatureVerificationResponse;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.razorpay.application.exception.RazorpayProviderException;
import com.kartik.payflow.payment.infrastructure.persistence.PaymentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RazorpaySignatureVerificationService {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final PaymentRepository paymentRepository;
    private final RazorpayProperties razorpayProperties;

    public RazorpaySignatureVerificationService(
            PaymentRepository paymentRepository,
            RazorpayProperties razorpayProperties
    ) {
        this.paymentRepository = paymentRepository;
        this.razorpayProperties = razorpayProperties;
    }

    public RazorpaySignatureVerificationResponse verifySignature(
            UUID userId,
            RazorpaySignatureVerificationRequest request
    ) {

        Payment payment = paymentRepository
                .findByRazorpayOrderIdAndUserId(
                        request.razorpayOrderId(),
                        userId
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Payment not found for Razorpay order"
                ));

        String keySecret = razorpayProperties.getKeySecret();

        if (keySecret == null || keySecret.isBlank()) {
            throw new RazorpayProviderException(
                    "Razorpay credentials are not configured"
            );
        }

        if (!isValidHexSignature(request.razorpaySignature())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid Razorpay signature"
            );
        }

        String payload = payment.getRazorpayOrderId()
                + "|"
                + request.razorpayPaymentId();

        String expectedSignature = calculateHmacSha256(
                payload,
                keySecret
        );

        boolean verified = MessageDigest.isEqual(
                HexFormat.of().parseHex(expectedSignature),
                HexFormat.of().parseHex(request.razorpaySignature())
        );

        if (!verified) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Razorpay signature verification failed"
            );
        }

        return new RazorpaySignatureVerificationResponse(
                payment.getId().toString(),
                payment.getRazorpayOrderId(),
                request.razorpayPaymentId(),
                true
        );
    }

    private String calculateHmacSha256(
            String payload,
            String secret
    ) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            SecretKeySpec secretKey = new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8),
                    HMAC_SHA256
            );

            mac.init(secretKey);

            byte[] hash = mac.doFinal(
                    payload.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(
                    "Unable to calculate Razorpay signature",
                    exception
            );
        }
    }

    private boolean isValidHexSignature(String signature) {
        return signature != null
                && signature.matches("[a-fA-F0-9]{64}");
    }
}
