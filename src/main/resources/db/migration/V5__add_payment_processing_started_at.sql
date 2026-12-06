ALTER TABLE payments
ADD COLUMN processing_started_at TIMESTAMPTZ;

CREATE INDEX idx_payments_stale_processing
ON payments (processing_started_at)
WHERE status = 'PROCESSING';
