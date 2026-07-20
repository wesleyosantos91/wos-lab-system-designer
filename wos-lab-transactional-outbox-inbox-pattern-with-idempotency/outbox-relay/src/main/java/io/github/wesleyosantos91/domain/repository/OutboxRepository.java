package io.github.wesleyosantos91.domain.repository;

import io.github.wesleyosantos91.domain.model.OutboxRecord;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxRepository {

    List<OutboxRecord> claimBatch(int batchSize, int maxAttempts, String instanceId);

    void markPublished(UUID id, Instant publishedAt);

    void markFailed(UUID id, String lastError, Instant nextAvailableAt);

    int recoverStuckLocks(Instant lockedBefore);

    Optional<Instant> oldestPendingOrFailedOccurredAt();
}
