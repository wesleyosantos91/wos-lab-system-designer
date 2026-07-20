package io.github.wesleyosantos91.shared.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OutboxEventEnvelope(
        UUID eventId,
        String eventType,
        int eventVersion,
        String aggregateType,
        UUID aggregateId,
        Instant occurredAt,
        String correlationId,
        String causationId,
        Map<String, Object> payload) {
}
