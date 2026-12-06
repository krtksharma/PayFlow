CREATE TABLE payments (
                          id UUID PRIMARY KEY,
                          user_id UUID NOT NULL REFERENCES users(id),
                          amount NUMERIC(19, 2) NOT NULL,
                          currency VARCHAR(3) NOT NULL,
                          status VARCHAR(20) NOT NULL,
                          created_at TIMESTAMPTZ NOT NULL,
                          version BIGINT NOT NULL DEFAULT 0,
                          idempotency_key VARCHAR(255),
                          request_fingerprint VARCHAR(64),
                          razorpay_order_id VARCHAR(255),

                          CONSTRAINT chk_payments_amount_positive CHECK (amount > 0),
                          CONSTRAINT chk_payments_currency_format CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT chk_payments_status CHECK (
        status IN ('CREATED', 'PROCESSING', 'COMPLETED', 'FAILED')
    ),
    CONSTRAINT uk_payments_user_idempotency
        UNIQUE (user_id, idempotency_key),
    CONSTRAINT uk_payments_razorpay_order_id
        UNIQUE (razorpay_order_id)
);

CREATE INDEX idx_payments_created_at
    ON payments (created_at DESC);

CREATE INDEX idx_payments_user_id
    ON payments (user_id);


CREATE TABLE payment_attempts (
                                  id UUID PRIMARY KEY,
                                  payment_id UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
                                  attempt_number INTEGER NOT NULL,
                                  status VARCHAR(20) NOT NULL,
                                  provider_reference VARCHAR(255),
                                  message VARCHAR(1000),
                                  created_at TIMESTAMPTZ NOT NULL,
                                  completed_at TIMESTAMPTZ,

                                  CONSTRAINT chk_payment_attempt_number CHECK (attempt_number > 0),
                                  CONSTRAINT chk_payment_attempt_status CHECK (
                                      status IN ('PROCESSING', 'SUCCEEDED', 'DECLINED', 'UNKNOWN')
                                      ),
                                  CONSTRAINT uk_payment_attempt_number
                                      UNIQUE (payment_id, attempt_number)
);

CREATE INDEX idx_payment_attempts_payment_id
    ON payment_attempts (payment_id);