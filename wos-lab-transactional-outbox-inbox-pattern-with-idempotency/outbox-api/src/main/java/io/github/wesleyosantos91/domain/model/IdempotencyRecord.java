package io.github.wesleyosantos91.domain.model;

import java.time.Instant;
import java.util.UUID;

public record IdempotencyRecord(
        UUID id,
        String clientId,
        String operation,
        String idempotencyKey,
        String requestHash,
        IdempotencyStatus status,
        UUID resourceId,
        Integer httpStatus,
        String responseBody,
        String errorCode,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt) {

    public static IdempotencyRecord processing(
            UUID id,
            String clientId,
            String operation,
            String idempotencyKey,
            String requestHash,
            Instant now,
            Instant expiresAt) {
        return new IdempotencyRecord(id, clientId, operation, idempotencyKey, requestHash,
                IdempotencyStatus.PROCESSING, null, null, null, null, now, now, expiresAt);
    }
}
