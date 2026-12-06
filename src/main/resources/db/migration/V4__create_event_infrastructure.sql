CREATE TABLE outbox_events (
                               id UUID PRIMARY KEY,
                               aggregate_type VARCHAR(50) NOT NULL,
                               aggregate_id UUID NOT NULL,
                               event_type VARCHAR(100) NOT NULL,
                               payload JSONB NOT NULL,
                               status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                               created_at TIMESTAMPTZ NOT NULL,
                               published_at TIMESTAMPTZ,

                               CONSTRAINT chk_outbox_status
                                   CHECK (status IN ('PENDING', 'PUBLISHED'))
);

CREATE INDEX idx_outbox_pending
    ON outbox_events (created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_outbox_aggregate
    ON outbox_events (aggregate_type, aggregate_id);


CREATE TABLE processed_kafka_events (
                                        event_id UUID PRIMARY KEY,
                                        processed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_processed_kafka_events_processed_at
    ON processed_kafka_events (processed_at);