package io.github.wesleyosantos91.domain.repository;

import io.github.wesleyosantos91.domain.model.IdempotencyRecord;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRepository {

    void insert(IdempotencyRecord record);

    Optional<IdempotencyRecord> findByClientOperationKey(String clientId, String operation, String idempotencyKey);

    void markCompleted(UUID id, UUID resourceId, int httpStatus, String responseBodyJson, Instant updatedAt);
}
