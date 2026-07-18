package io.github.wesleyosantos91.shared.event;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentEventTypeTest {

    @Test
    void hasExpectedValues() {
        assertThat(PaymentEventType.values()).containsExactly(PaymentEventType.PAYMENT_CREATED);
        assertThat(PaymentEventType.valueOf("PAYMENT_CREATED")).isEqualTo(PaymentEventType.PAYMENT_CREATED);
    }
}
