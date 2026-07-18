INSERT INTO tb_idempotency (
    id, client_id, operation, idempotency_key, request_hash, status,
    resource_id, http_status, response_body, created_at, updated_at, expires_at
) VALUES
(
    '10000000-0000-0000-0000-000000000001',
    'client-mobile','CREATE_PAYMENT','idem-completed-001',repeat('a',64),'COMPLETED',
    '20000000-0000-0000-0000-000000000001',201,
    '{"paymentId":"20000000-0000-0000-0000-000000000001","status":"COMPLETED"}'::JSONB,
    CURRENT_TIMESTAMP - INTERVAL '10 minutes',
    CURRENT_TIMESTAMP - INTERVAL '9 minutes',
    CURRENT_TIMESTAMP + INTERVAL '24 hours'
),
(
    '10000000-0000-0000-0000-000000000002',
    'client-web','CREATE_PAYMENT','idem-processing-001',repeat('b',64),'PROCESSING',
    '20000000-0000-0000-0000-000000000002',NULL,NULL,
    CURRENT_TIMESTAMP - INTERVAL '2 minutes',
    CURRENT_TIMESTAMP - INTERVAL '2 minutes',
    CURRENT_TIMESTAMP + INTERVAL '24 hours'
),
(
    '10000000-0000-0000-0000-000000000003',
    'client-partner','CREATE_PAYMENT','idem-failed-001',repeat('c',64),'FAILED',
    NULL,422,'{"title":"Pagamento rejeitado","status":422}'::JSONB,
    CURRENT_TIMESTAMP - INTERVAL '30 minutes',
    CURRENT_TIMESTAMP - INTERVAL '29 minutes',
    CURRENT_TIMESTAMP + INTERVAL '24 hours'
)
ON CONFLICT (client_id, operation, idempotency_key) DO NOTHING;

INSERT INTO tb_payments (
    id,idempotency_id,external_reference,payer_account_id,payee_account_id,
    amount,currency,status,description,version,created_at,updated_at
) VALUES
(
    '20000000-0000-0000-0000-000000000001',
    '10000000-0000-0000-0000-000000000001',
    'PAY-LOCAL-0001','ACC-1001','ACC-2001',150.7500,'BRL','COMPLETED',
    'Pagamento local já concluído',1,
    CURRENT_TIMESTAMP - INTERVAL '10 minutes',
    CURRENT_TIMESTAMP - INTERVAL '9 minutes'
),
(
    '20000000-0000-0000-0000-000000000002',
    '10000000-0000-0000-0000-000000000002',
    'PAY-LOCAL-0002','ACC-1002','ACC-2002',89.9000,'BRL','PENDING',
    'Pagamento aguardando publicação',0,
    CURRENT_TIMESTAMP - INTERVAL '2 minutes',
    CURRENT_TIMESTAMP - INTERVAL '2 minutes'
)
ON CONFLICT (external_reference) DO NOTHING;

INSERT INTO tb_message_outbox (
    id,aggregate_type,aggregate_id,event_type,event_version,payload,headers,status,
    attempts,occurred_at,available_at,published_at,correlation_id,causation_id,trace_id
) VALUES
(
    '30000000-0000-0000-0000-000000000001',
    'PAYMENT','20000000-0000-0000-0000-000000000001','PaymentCompleted',1,
    '{"eventId":"30000000-0000-0000-0000-000000000001","paymentId":"20000000-0000-0000-0000-000000000001","amount":150.7500,"currency":"BRL","status":"COMPLETED"}'::JSONB,
    '{"contentType":"application/json","schemaVersion":"1"}'::JSONB,
    'PUBLISHED',1,
    CURRENT_TIMESTAMP - INTERVAL '10 minutes',
    CURRENT_TIMESTAMP - INTERVAL '10 minutes',
    CURRENT_TIMESTAMP - INTERVAL '9 minutes',
    'corr-local-0001','idem-completed-001','trace-local-0001'
),
(
    '30000000-0000-0000-0000-000000000002',
    'PAYMENT','20000000-0000-0000-0000-000000000002','PaymentCreated',1,
    '{"eventId":"30000000-0000-0000-0000-000000000002","paymentId":"20000000-0000-0000-0000-000000000002","amount":89.9000,"currency":"BRL","status":"PENDING"}'::JSONB,
    '{"contentType":"application/json","schemaVersion":"1"}'::JSONB,
    'PENDING',0,
    CURRENT_TIMESTAMP - INTERVAL '2 minutes',
    CURRENT_TIMESTAMP - INTERVAL '2 minutes',
    NULL,
    'corr-local-0002','idem-processing-001','trace-local-0002'
)
ON CONFLICT (id) DO NOTHING;
