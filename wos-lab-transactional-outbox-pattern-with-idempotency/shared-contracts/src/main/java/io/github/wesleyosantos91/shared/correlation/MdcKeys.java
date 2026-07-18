package io.github.wesleyosantos91.shared.correlation;

public final class MdcKeys {

    public static final String CORRELATION_ID = "correlationId";
    public static final String CAUSATION_ID = "causationId";
    public static final String OUTBOX_TRACE_ID = "outboxTraceId";
    public static final String CLIENT_ID = "clientId";
    public static final String OUTBOX_EVENT_ID = "outboxEventId";

    private MdcKeys() {
    }
}
