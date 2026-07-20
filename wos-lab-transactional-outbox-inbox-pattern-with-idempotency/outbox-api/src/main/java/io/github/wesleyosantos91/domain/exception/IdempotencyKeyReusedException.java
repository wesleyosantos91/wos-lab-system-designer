package io.github.wesleyosantos91.domain.exception;

public class IdempotencyKeyReusedException extends RuntimeException {

    private final String clientId;
    private final String operation;
    private final String idempotencyKey;

    public IdempotencyKeyReusedException(String clientId, String operation, String idempotencyKey) {
        super("Idempotency-Key '%s' reutilizada com payload diferente para operation '%s' e client '%s'"
                .formatted(idempotencyKey, operation, clientId));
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
