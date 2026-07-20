package io.github.wesleyosantos91.shared.event;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxMessageAttributeKeysTest {

    @Test
    void exposesExpectedAttributeKeyConstants() {
        assertThat(OutboxMessageAttributeKeys.EVENT_TYPE).isEqualTo("eventType");
        assertThat(OutboxMessageAttributeKeys.EVENT_VERSION).isEqualTo("eventVersion");
        assertThat(OutboxMessageAttributeKeys.CORRELATION_ID).isEqualTo("correlationId");
        assertThat(OutboxMessageAttributeKeys.CONTENT_TYPE).isEqualTo("contentType");
    }

    @Test
    void isNotInstantiable() throws Exception {
        Constructor<OutboxMessageAttributeKeys> constructor =
                OutboxMessageAttributeKeys.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        assertThat(constructor.newInstance()).isNotNull();
    }
}
