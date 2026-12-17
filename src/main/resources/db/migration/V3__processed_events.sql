CREATE TABLE processed_verification_events (
    event_id UUID PRIMARY KEY,
    reference VARCHAR(25) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('DOCUMENT_PRESENT', 'REVIEW_REQUIRED')),
    processed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
