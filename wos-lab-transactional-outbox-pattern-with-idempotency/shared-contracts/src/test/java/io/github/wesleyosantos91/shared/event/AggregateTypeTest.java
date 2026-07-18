package io.github.wesleyosantos91.shared.event;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AggregateTypeTest {

    @Test
    void hasExpectedValues() {
        assertThat(AggregateType.values()).containsExactly(AggregateType.PAYMENT);
        assertThat(AggregateType.valueOf("PAYMENT")).isEqualTo(AggregateType.PAYMENT);
    }
}
