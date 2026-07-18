package io.github.wesleyosantos91.shared.correlation;

public final class MdcKeys {

    public static final String CORRELATION_ID = "correlationId";
    public static final String CAUSATION_ID = "causationId";
    public static final String TRACE_ID = "traceId";
    public static final String SPAN_ID = "spanId";
    public static final String CLIENT_ID = "clientId";
    public static final String OUTBOX_EVENT_ID = "outboxEventId";

    private MdcKeys() {
    }
}
