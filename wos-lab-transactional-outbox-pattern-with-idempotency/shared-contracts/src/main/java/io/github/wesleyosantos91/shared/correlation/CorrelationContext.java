package io.github.wesleyosantos91.shared.correlation;

import java.util.UUID;

public record CorrelationContext(String correlationId, String causationId, String traceId) {

    public static CorrelationContext newRoot() {
        String id = UUID.randomUUID().toString();
        return new CorrelationContext(id, id, id);
    }
}
