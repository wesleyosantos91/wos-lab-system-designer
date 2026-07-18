package io.github.wesleyosantos91.domain.model;

import io.github.wesleyosantos91.shared.outbox.OutboxStatus;

import java.time.Instant;
import java.util.UUID;

public record OutboxMessage(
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

    public static OutboxMessage pending(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            int eventVersion,
            String payloadJson,
            String headersJson,
            Instant now,
            String correlationId,
            String causationId,
            String traceId) {
        return new OutboxMessage(id, aggregateType, aggregateId, eventType, eventVersion,
                payloadJson, headersJson, OutboxStatus.PENDING, 0, now, now,
                correlationId, causationId, traceId);
    }
}
