package io.github.wesleyosantos91.domain.model;

import io.github.wesleyosantos91.shared.outbox.OutboxStatus;

import java.time.Instant;
import java.util.UUID;

public record OutboxRecord(
        UUID id,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        int eventVersion,
        String payloadJson,
        String headersJson,
        OutboxStatus status,
        int attempts,
        Instant occurredAt,
        Instant availableAt,
        String correlationId,
        String causationId,
        String traceId) {
}
