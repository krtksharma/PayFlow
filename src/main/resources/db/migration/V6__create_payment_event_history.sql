CREATE TABLE payment_event_history (
    event_id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments(id),
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL,
    payment_created_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_payment_event_history_amount
        CHECK (amount > 0),

    CONSTRAINT chk_payment_event_history_status
        CHECK (status IN ('CREATED', 'PROCESSING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_payment_event_history_payment_id
    ON payment_event_history (payment_id, consumed_at);
