package io.github.wesleyosantos91.core.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CanonicalJsonHasherTest {

    record Payload(String externalReference, BigDecimal amount, String currency) {
    }

    static final class Unserializable {
        public String getValue() {
            throw new RuntimeException("boom");
        }
    }

    @Test
    void isDeterministicForEquivalentContent() {
        String hashA = CanonicalJsonHasher.sha256Hex(new Payload("PAY-0001", new BigDecimal("150.75"), "BRL"));
        String hashB = CanonicalJsonHasher.sha256Hex(new Payload("PAY-0001", new BigDecimal("150.75"), "BRL"));

        assertThat(hashA).isEqualTo(hashB);
    }

    @Test
    void producesDifferentHashesForDifferentContent() {
        String hashA = CanonicalJsonHasher.sha256Hex(new Payload("PAY-0001", new BigDecimal("150.75"), "BRL"));
        String hashB = CanonicalJsonHasher.sha256Hex(new Payload("PAY-0001", new BigDecimal("999.99"), "BRL"));

        assertThat(hashA).isNotEqualTo(hashB);
    }

    @Test
    void producesA64CharacterHexSha256Digest() {
        String hash = CanonicalJsonHasher.sha256Hex(new Payload("PAY-0001", new BigDecimal("150.75"), "BRL"));

        assertThat(hash).hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    void wrapsSerializationFailureInIllegalStateException() {
        assertThatThrownBy(() -> CanonicalJsonHasher.sha256Hex(new Unserializable()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hash canônico");
    }
}
