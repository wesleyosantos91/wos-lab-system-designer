package io.github.wesleyosantos91.shared.outbox;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxStatusTest {

    @Test
    void hasExpectedValues() {
        assertThat(OutboxStatus.values()).containsExactly(
                OutboxStatus.PENDING, OutboxStatus.PROCESSING, OutboxStatus.PUBLISHED, OutboxStatus.FAILED);
        assertThat(OutboxStatus.valueOf("PENDING")).isEqualTo(OutboxStatus.PENDING);
    }
}
