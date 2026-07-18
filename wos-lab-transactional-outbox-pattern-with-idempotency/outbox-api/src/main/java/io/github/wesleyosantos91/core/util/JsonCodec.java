package io.github.wesleyosantos91.core.util;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

public final class JsonCodec {

    private JsonCodec() {
    }

    public static String writeValueAsString(ObjectMapper mapper, Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalStateException("Falha ao serializar valor para JSON", e);
        }
    }

    public static <T> T readValue(ObjectMapper mapper, String json, Class<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JacksonException e) {
            throw new IllegalStateException("Falha ao desserializar valor JSON", e);
        }
    }
}
