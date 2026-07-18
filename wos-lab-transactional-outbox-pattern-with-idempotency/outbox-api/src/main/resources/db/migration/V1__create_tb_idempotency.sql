CREATE TABLE tb_idempotency (
    id UUID PRIMARY KEY,
    client_id VARCHAR(100) NOT NULL,
    operation VARCHAR(100) NOT NULL,
    idempotency_key VARCHAR(150) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PROCESSING',
    resource_id UUID,
    http_status SMALLINT,
    response_body JSONB,
    error_code VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_tb_idempotency_request UNIQUE (client_id, operation, idempotency_key),
    CONSTRAINT ck_tb_idempotency_status CHECK (status IN ('PROCESSING','COMPLETED','FAILED')),
    CONSTRAINT ck_tb_idempotency_http_status CHECK (http_status IS NULL OR http_status BETWEEN 100 AND 599),
    CONSTRAINT ck_tb_idempotency_expiration CHECK (expires_at > created_at),
    CONSTRAINT ck_tb_idempotency_completed_response CHECK (
        status <> 'COMPLETED' OR (http_status IS NOT NULL AND response_body IS NOT NULL)
    )
);

CREATE INDEX idx_tb_idempotency_expires_at
    ON tb_idempotency (expires_at);

CREATE INDEX idx_tb_idempotency_status_updated_at
    ON tb_idempotency (status, updated_at);
