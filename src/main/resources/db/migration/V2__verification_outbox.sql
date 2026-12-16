CREATE TABLE verification_outbox (
    event_id UUID PRIMARY KEY,
    reference VARCHAR(25) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ
);
CREATE INDEX verification_outbox_pending_idx ON verification_outbox(created_at) WHERE published_at IS NULL;
