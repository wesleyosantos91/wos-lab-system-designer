package io.github.wesleyosantos91.infrastructure.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class InboxMetrics {

    private final Counter processedCounter;
    private final Counter duplicateCounter;
    private final Timer processingLatencyTimer;

    public InboxMetrics(MeterRegistry registry) {
        this.processedCounter = Counter.builder("inbox.process.total")
                .tag("outcome", "processed")
                .register(registry);
        this.duplicateCounter = Counter.builder("inbox.process.total")
                .tag("outcome", "duplicate")
                .register(registry);
        this.processingLatencyTimer = Timer.builder("inbox.process.latency")
                .register(registry);
    }

    public void recordProcessed(Instant occurredAt) {
        processedCounter.increment();
        processingLatencyTimer.record(Duration.between(occurredAt, Instant.now()));
    }

    public void recordDuplicate() {
        duplicateCounter.increment();
    }
}
