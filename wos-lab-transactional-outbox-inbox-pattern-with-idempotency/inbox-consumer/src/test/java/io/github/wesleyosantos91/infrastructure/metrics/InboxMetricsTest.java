package io.github.wesleyosantos91.infrastructure.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class InboxMetricsTest {

    @Test
    void recordProcessedIncrementsOnlyTheProcessedCounterAndRecordsLatency() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        InboxMetrics metrics = new InboxMetrics(registry);
        Instant occurredAt = Instant.now().minus(Duration.ofSeconds(5));

        metrics.recordProcessed(occurredAt);

        assertThat(processedCounter(registry).count()).isEqualTo(1.0);
        assertThat(duplicateCounter(registry).count()).isEqualTo(0.0);
        assertThat(latencyTimer(registry).count()).isEqualTo(1);
        assertThat(latencyTimer(registry).totalTime(java.util.concurrent.TimeUnit.MILLISECONDS))
                .isGreaterThanOrEqualTo(5000.0);
    }

    @Test
    void recordDuplicateIncrementsOnlyTheDuplicateCounter() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        InboxMetrics metrics = new InboxMetrics(registry);

        metrics.recordDuplicate();

        assertThat(duplicateCounter(registry).count()).isEqualTo(1.0);
        assertThat(processedCounter(registry).count()).isEqualTo(0.0);
    }

    private static Counter processedCounter(SimpleMeterRegistry registry) {
        return registry.get("inbox.process.total").tag("outcome", "processed").counter();
    }

    private static Counter duplicateCounter(SimpleMeterRegistry registry) {
        return registry.get("inbox.process.total").tag("outcome", "duplicate").counter();
    }

    private static Timer latencyTimer(SimpleMeterRegistry registry) {
        return registry.get("inbox.process.latency").timer();
    }
}
