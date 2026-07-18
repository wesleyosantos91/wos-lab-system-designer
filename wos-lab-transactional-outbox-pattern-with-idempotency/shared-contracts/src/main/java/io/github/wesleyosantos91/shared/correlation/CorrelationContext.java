package io.github.wesleyosantos91.shared.correlation;

import java.util.UUID;

public record CorrelationContext(String correlationId, String causationId, String traceId) {

    public static CorrelationContext newRoot() {
        String id = UUID.randomUUID().toString();
        return new CorrelationContext(id, id, id);
    }

    // reaproveita um correlationId existente (ex.: MDC da requisição HTTP); sem ele, cai para newRoot()
    public static CorrelationContext newRoot(String correlationId) {
        if (correlationId == null || correlationId.isBlank()) {
            return newRoot();
        }
        String eventId = UUID.randomUUID().toString();
        return new CorrelationContext(correlationId, eventId, correlationId);
    }
}
