package io.github.wesleyosantos91.domain.exception;

public class IdempotencyPendingTimeoutException extends RuntimeException {

    private final String clientId;
    private final String operation;
    private final String idempotencyKey;

    public IdempotencyPendingTimeoutException(String clientId, String operation, String idempotencyKey) {
        super("Requisição concorrente com Idempotency-Key '%s' ainda em processamento após o tempo limite de espera"
                .formatted(idempotencyKey));
        this.clientId = clientId;
        this.operation = operation;
        this.idempotencyKey = idempotencyKey;
    }

    public String clientId() {
        return clientId;
    }

    public String operation() {
        return operation;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }
}
