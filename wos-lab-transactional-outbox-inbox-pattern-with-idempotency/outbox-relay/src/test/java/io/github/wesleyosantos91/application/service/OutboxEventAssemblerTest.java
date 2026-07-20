package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.core.mapper.OutboxEventMapperImpl;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import io.github.wesleyosantos91.shared.outbox.OutboxStatus;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxEventAssemblerTest {

    private final OutboxEventAssembler assembler =
            new OutboxEventAssembler(JsonMapper.builder().build(), new OutboxEventMapperImpl());

    @Test
    void assemblesEnvelopeFromValidJsonPayload() {
        OutboxRecord record = record("{\"paymentId\":\"20000000-0000-0000-0000-000000000001\"}");

        OutboxEventEnvelope envelope = assembler.toEnvelope(record);

        assertThat(envelope.eventId()).isEqualTo(record.id());
        assertThat(envelope.eventType()).isEqualTo(record.eventType());
        assertThat(envelope.payload()).containsEntry("paymentId", "20000000-0000-0000-0000-000000000001");
    }

    @Test
    void throwsIllegalStateExceptionWhenPayloadIsNotAJsonObject() {
        OutboxRecord record = record("\"not-a-map\"");

        assertThatThrownBy(() -> assembler.toEnvelope(record)).isInstanceOf(IllegalStateException.class);
    }

    private static OutboxRecord record(String payloadJson) {
        return new OutboxRecord(UUID.randomUUID(), "PAYMENT", UUID.randomUUID(), "PAYMENT_CREATED", 1,
                payloadJson, "{}", OutboxStatus.PENDING, 0, Instant.now(), Instant.now(), "corr", "cause", "trace");
    }
}
