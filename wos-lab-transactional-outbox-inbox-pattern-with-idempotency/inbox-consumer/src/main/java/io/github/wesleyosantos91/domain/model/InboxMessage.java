package io.github.wesleyosantos91.domain.model;

import java.time.Instant;
import java.util.UUID;

public record InboxMessage(
        UUID id,
        UUID eventId,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        int eventVersion,
        String payloadJson,
        String correlationId,
        String causationId,
        Instant occurredAt,
        Instant receivedAt) {
}
