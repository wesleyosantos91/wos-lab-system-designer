CREATE TABLE tb_message_inbox (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(150) NOT NULL,
    event_version INTEGER NOT NULL DEFAULT 1,
    payload JSONB NOT NULL,
    correlation_id VARCHAR(100),
    causation_id VARCHAR(100),
    occurred_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tb_message_inbox_event_id UNIQUE (event_id),
    CONSTRAINT ck_tb_message_inbox_event_version CHECK (event_version > 0)
);

CREATE INDEX idx_tb_message_inbox_aggregate
    ON tb_message_inbox (aggregate_type, aggregate_id, occurred_at);

CREATE INDEX idx_tb_message_inbox_received_at
    ON tb_message_inbox (received_at);
