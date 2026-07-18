package io.github.wesleyosantos91.infrastructure.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentMetricsTest {

    @Test
    void eachRecordMethodIncrementsOnlyItsOwnOutcomeCounter() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        PaymentMetrics metrics = new PaymentMetrics(registry);

        metrics.recordFresh();
        metrics.recordFresh();
        metrics.recordReplayed();
        metrics.recordConflicted();

        assertThat(counter(registry, "fresh").count()).isEqualTo(2.0);
        assertThat(counter(registry, "replayed").count()).isEqualTo(1.0);
        assertThat(counter(registry, "conflicted").count()).isEqualTo(1.0);
    }

    private static Counter counter(SimpleMeterRegistry registry, String outcome) {
        return registry.get("payment.idempotency.outcome.total").tag("outcome", outcome).counter();
    }
}
