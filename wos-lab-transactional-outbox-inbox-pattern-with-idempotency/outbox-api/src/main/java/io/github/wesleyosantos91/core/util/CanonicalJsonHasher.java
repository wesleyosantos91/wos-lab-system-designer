package io.github.wesleyosantos91.core.util;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class CanonicalJsonHasher {

    private static final JsonMapper CANONICAL_MAPPER = JsonMapper.builder()
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .build();

    private CanonicalJsonHasher() {
    }

    public static String sha256Hex(Object payload) {
        try {
            byte[] canonicalJson = CANONICAL_MAPPER.writeValueAsBytes(payload);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonicalJson);
            return HexFormat.of().formatHex(hash);
        } catch (JacksonException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Falha ao calcular o hash canônico da requisição", e);
        }
    }
}
