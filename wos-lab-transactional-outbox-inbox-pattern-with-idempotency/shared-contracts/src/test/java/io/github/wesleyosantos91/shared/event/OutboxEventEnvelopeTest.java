package io.github.wesleyosantos91.shared.event;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxEventEnvelopeTest {

    @Test
    void exposesAllProvidedFields() {
        UUID eventId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        Map<String, Object> payload = Map.of("paymentId", "20000000-0000-0000-0000-000000000001");

        OutboxEventEnvelope envelope = new OutboxEventEnvelope(
                eventId, "PAYMENT_CREATED", 1, "PAYMENT", aggregateId, occurredAt,
                "corr-1", "cause-1", payload);

        assertThat(envelope.eventId()).isEqualTo(eventId);
        assertThat(envelope.eventType()).isEqualTo("PAYMENT_CREATED");
        assertThat(envelope.eventVersion()).isEqualTo(1);
        assertThat(envelope.aggregateType()).isEqualTo("PAYMENT");
        assertThat(envelope.aggregateId()).isEqualTo(aggregateId);
        assertThat(envelope.occurredAt()).isEqualTo(occurredAt);
        assertThat(envelope.correlationId()).isEqualTo("corr-1");
        assertThat(envelope.causationId()).isEqualTo("cause-1");
        assertThat(envelope.payload()).isEqualTo(payload);
    }
}
