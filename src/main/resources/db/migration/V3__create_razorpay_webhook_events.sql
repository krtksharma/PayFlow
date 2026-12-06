CREATE TABLE razorpay_webhook_events (
                                         id UUID PRIMARY KEY,
                                         event_id VARCHAR(255) NOT NULL UNIQUE,
                                         event_type VARCHAR(100) NOT NULL,
                                         razorpay_order_id VARCHAR(255),
                                         razorpay_payment_id VARCHAR(255),
                                         processing_status VARCHAR(20) NOT NULL,
                                         received_at TIMESTAMPTZ NOT NULL,
                                         processed_at TIMESTAMPTZ NOT NULL,

                                         CONSTRAINT chk_webhook_processing_status
                                             CHECK (processing_status IN ('PROCESSED', 'IGNORED'))
);

CREATE INDEX idx_webhook_events_order_id
    ON razorpay_webhook_events (razorpay_order_id);

CREATE INDEX idx_webhook_events_payment_id
    ON razorpay_webhook_events (razorpay_payment_id);