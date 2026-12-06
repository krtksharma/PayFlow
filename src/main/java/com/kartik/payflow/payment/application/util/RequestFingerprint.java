package com.kartik.payflow.payment.application.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String payment(
            BigDecimal amount,
            String currency
    ) {
        String normalizedAmount = amount
                .stripTrailingZeros()
                .toPlainString();

        String normalizedCurrency = currency
                .trim()
                .toUpperCase(Locale.ROOT);

        String canonicalRequest =
                normalizedAmount + "|" + normalizedCurrency;

        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    canonicalRequest.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 is not available",
                    exception
            );
        }
    }
}