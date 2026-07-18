package io.github.wesleyosantos91.infrastructure.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class PaymentMetrics {

    private final Counter freshCounter;
    private final Counter replayedCounter;
    private final Counter conflictedCounter;

    public PaymentMetrics(MeterRegistry registry) {
        this.freshCounter = Counter.builder("payment.idempotency.outcome.total")
                .tag("outcome", "fresh")
                .register(registry);
        this.replayedCounter = Counter.builder("payment.idempotency.outcome.total")
                .tag("outcome", "replayed")
                .register(registry);
        this.conflictedCounter = Counter.builder("payment.idempotency.outcome.total")
                .tag("outcome", "conflicted")
                .register(registry);
    }

    public void recordFresh() {
        freshCounter.increment();
    }

    public void recordReplayed() {
        replayedCounter.increment();
    }

    public void recordConflicted() {
        conflictedCounter.increment();
    }
}
