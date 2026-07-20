CREATE TABLE tb_payments (
    id UUID PRIMARY KEY,
    idempotency_id UUID NOT NULL,
    external_reference VARCHAR(100) NOT NULL,
    payer_account_id VARCHAR(100) NOT NULL,
    payee_account_id VARCHAR(100) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    currency CHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    description VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tb_payments_idempotency FOREIGN KEY (idempotency_id) REFERENCES tb_idempotency(id),
    CONSTRAINT uk_tb_payments_idempotency UNIQUE (idempotency_id),
    CONSTRAINT uk_tb_payments_external_reference UNIQUE (external_reference),
    CONSTRAINT ck_tb_payments_accounts CHECK (payer_account_id <> payee_account_id),
    CONSTRAINT ck_tb_payments_amount CHECK (amount > 0),
    CONSTRAINT ck_tb_payments_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_tb_payments_status CHECK (
        status IN ('PENDING','PROCESSING','COMPLETED','FAILED','CANCELLED')
    )
);

CREATE INDEX idx_tb_payments_status_created_at
    ON tb_payments (status, created_at);

CREATE INDEX idx_tb_payments_payer_created_at
    ON tb_payments (payer_account_id, created_at DESC);

CREATE INDEX idx_tb_payments_payee_created_at
    ON tb_payments (payee_account_id, created_at DESC);
