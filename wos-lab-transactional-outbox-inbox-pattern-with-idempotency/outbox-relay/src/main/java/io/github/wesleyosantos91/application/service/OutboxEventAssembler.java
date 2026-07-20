package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.core.mapper.OutboxEventMapper;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Component
public class OutboxEventAssembler {

    private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final OutboxEventMapper outboxEventMapper;

    public OutboxEventAssembler(ObjectMapper objectMapper, OutboxEventMapper outboxEventMapper) {
        this.objectMapper = objectMapper;
        this.outboxEventMapper = outboxEventMapper;
    }

    public OutboxEventEnvelope toEnvelope(OutboxRecord record) {
        return outboxEventMapper.toEnvelope(record, parsePayload(record.payloadJson()));
    }

    private Map<String, Object> parsePayload(String payloadJson) {
        try {
            return objectMapper.readValue(payloadJson, PAYLOAD_TYPE);
        } catch (JacksonException e) {
            throw new IllegalStateException("Falha ao desserializar payload da mensagem de outbox", e);
        }
    }
}
