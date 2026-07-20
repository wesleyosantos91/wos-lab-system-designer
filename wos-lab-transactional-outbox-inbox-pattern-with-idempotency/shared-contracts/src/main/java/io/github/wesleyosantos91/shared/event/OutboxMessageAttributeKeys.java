package io.github.wesleyosantos91.shared.event;

public final class OutboxMessageAttributeKeys {

    public static final String EVENT_TYPE = "eventType";
    public static final String EVENT_VERSION = "eventVersion";
    public static final String CORRELATION_ID = "correlationId";
    public static final String CONTENT_TYPE = "contentType";

    private OutboxMessageAttributeKeys() {
    }
}
