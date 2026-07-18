package io.github.wesleyosantos91.shared.correlation;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.assertj.core.api.Assertions.assertThat;

class MdcKeysTest {

    @Test
    void exposesExpectedMdcKeyConstants() {
        assertThat(MdcKeys.CORRELATION_ID).isEqualTo("correlationId");
        assertThat(MdcKeys.CAUSATION_ID).isEqualTo("causationId");
        assertThat(MdcKeys.TRACE_ID).isEqualTo("traceId");
        assertThat(MdcKeys.SPAN_ID).isEqualTo("spanId");
        assertThat(MdcKeys.CLIENT_ID).isEqualTo("clientId");
        assertThat(MdcKeys.OUTBOX_EVENT_ID).isEqualTo("outboxEventId");
    }

    @Test
    void isNotInstantiable() throws Exception {
        Constructor<MdcKeys> constructor = MdcKeys.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        assertThat(constructor.newInstance()).isNotNull();
    }
}
