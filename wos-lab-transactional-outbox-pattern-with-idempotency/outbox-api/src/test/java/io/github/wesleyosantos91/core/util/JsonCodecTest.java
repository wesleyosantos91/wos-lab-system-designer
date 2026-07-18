package io.github.wesleyosantos91.core.util;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonCodecTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    record Sample(String name, int value) {
    }

    static final class Unserializable {
        public String getValue() {
            throw new RuntimeException("boom");
        }
    }

    @Test
    void writesAndReadsBackARecord() {
        Sample sample = new Sample("payment", 42);

        String json = JsonCodec.writeValueAsString(mapper, sample);
        Sample roundTripped = JsonCodec.readValue(mapper, json, Sample.class);

        assertThat(roundTripped).isEqualTo(sample);
    }

    @Test
    void wrapsSerializationFailureInIllegalStateException() {
        assertThatThrownBy(() -> JsonCodec.writeValueAsString(mapper, new Unserializable()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("serializar");
    }

    @Test
    void wrapsDeserializationFailureInIllegalStateException() {
        assertThatThrownBy(() -> JsonCodec.readValue(mapper, "{not-valid-json", Sample.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("desserializar");
    }
}
