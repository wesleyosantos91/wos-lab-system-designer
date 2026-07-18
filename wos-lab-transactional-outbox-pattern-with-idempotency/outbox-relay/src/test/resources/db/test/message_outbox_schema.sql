CREATE TABLE tb_message_outbox (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(150) NOT NULL,
    event_version INTEGER NOT NULL DEFAULT 1,
    payload JSONB NOT NULL,
    headers JSONB NOT NULL DEFAULT '{}'::JSONB,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    available_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_at TIMESTAMPTZ,
    locked_by VARCHAR(150),
    published_at TIMESTAMPTZ,
    last_error TEXT,
    correlation_id VARCHAR(100),
    causation_id VARCHAR(100),
    trace_id VARCHAR(100),
    CONSTRAINT ck_tb_message_outbox_event_version CHECK (event_version > 0),
    CONSTRAINT ck_tb_message_outbox_attempts CHECK (attempts >= 0),
    CONSTRAINT ck_tb_message_outbox_status CHECK (
        status IN ('PENDING','PROCESSING','PUBLISHED','FAILED')
    ),
    CONSTRAINT ck_tb_message_outbox_published_at CHECK (
        status <> 'PUBLISHED' OR published_at IS NOT NULL
    ),
    CONSTRAINT ck_tb_message_outbox_lock CHECK (
        status <> 'PROCESSING' OR (locked_at IS NOT NULL AND locked_by IS NOT NULL)
    )
);

CREATE INDEX idx_tb_message_outbox_polling
    ON tb_message_outbox (status, available_at, occurred_at)
    WHERE status IN ('PENDING','FAILED');

CREATE INDEX idx_tb_message_outbox_aggregate
    ON tb_message_outbox (aggregate_type, aggregate_id, occurred_at);

CREATE INDEX idx_tb_message_outbox_locked_at
    ON tb_message_outbox (locked_at)
    WHERE status = 'PROCESSING';
