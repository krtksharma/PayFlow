CREATE UNIQUE INDEX uk_payment_attempt_provider_reference
    ON payment_attempts (provider_reference)
    WHERE provider_reference IS NOT NULL;
