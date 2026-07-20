package io.github.wesleyosantos91.infrastructure.metrics;

import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class OutboxMetrics {

    private final Counter publishedCounter;
    private final Counter failedCounter;
    private final Counter deadLetteredCounter;

    public OutboxMetrics(MeterRegistry registry, OutboxRepository outboxRepository) {
        this.publishedCounter = Counter.builder("outbox.publish.total")
                .tag("outcome", "success")
                .register(registry);
        this.failedCounter = Counter.builder("outbox.publish.total")
                .tag("outcome", "failure")
                .register(registry);
        this.deadLetteredCounter = Counter.builder("outbox.dead_letter.total")
                .register(registry);
        Gauge.builder("outbox.lag.seconds", outboxRepository, OutboxMetrics::lagSeconds)
                .register(registry);
    }

    public void recordPublished() {
        publishedCounter.increment();
    }

    public void recordFailed() {
        failedCounter.increment();
    }

    public void recordDeadLettered() {
        deadLetteredCounter.increment();
    }

    private static double lagSeconds(OutboxRepository outboxRepository) {
        try {
            return outboxRepository.oldestPendingOrFailedOccurredAt()
                    .map(occurredAt -> (double) Duration.between(occurredAt, Instant.now()).toSeconds())
                    .orElse(0.0);
        } catch (RuntimeException e) {
            return 0.0;
        }
    }
}
