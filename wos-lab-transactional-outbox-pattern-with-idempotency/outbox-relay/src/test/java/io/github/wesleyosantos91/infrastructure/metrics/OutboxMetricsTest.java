package io.github.wesleyosantos91.infrastructure.metrics;

import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxMetricsTest {

    @Test
    void recordPublishedIncrementsOnlyTheSuccessCounter() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxMetrics metrics = new OutboxMetrics(registry, mock(OutboxRepository.class));

        metrics.recordPublished();

        assertThat(successCounter(registry).count()).isEqualTo(1.0);
        assertThat(failureCounter(registry).count()).isEqualTo(0.0);
    }

    @Test
    void recordFailedIncrementsOnlyTheFailureCounter() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxMetrics metrics = new OutboxMetrics(registry, mock(OutboxRepository.class));

        metrics.recordFailed();

        assertThat(failureCounter(registry).count()).isEqualTo(1.0);
        assertThat(successCounter(registry).count()).isEqualTo(0.0);
    }

    @Test
    void recordDeadLetteredIncrementsTheDeadLetterCounter() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxMetrics metrics = new OutboxMetrics(registry, mock(OutboxRepository.class));

        metrics.recordDeadLettered();

        assertThat(registry.get("outbox.dead_letter.total").counter().count()).isEqualTo(1.0);
    }

    @Test
    void lagGaugeReportsAgeOfTheOldestPendingOrFailedMessage() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxRepository outboxRepository = mock(OutboxRepository.class);
        Instant occurredAt = Instant.now().minus(Duration.ofSeconds(90));
        when(outboxRepository.oldestPendingOrFailedOccurredAt()).thenReturn(Optional.of(occurredAt));
        new OutboxMetrics(registry, outboxRepository);

        double lag = lagGauge(registry).value();

        assertThat(lag).isGreaterThanOrEqualTo(90.0);
    }

    @Test
    void lagGaugeIsZeroWhenNothingIsPendingOrFailed() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxRepository outboxRepository = mock(OutboxRepository.class);
        when(outboxRepository.oldestPendingOrFailedOccurredAt()).thenReturn(Optional.empty());
        new OutboxMetrics(registry, outboxRepository);

        assertThat(lagGauge(registry).value()).isEqualTo(0.0);
    }

    @Test
    void lagGaugeIsZeroWhenTheRepositoryQueryFails() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        OutboxRepository outboxRepository = mock(OutboxRepository.class);
        when(outboxRepository.oldestPendingOrFailedOccurredAt()).thenThrow(new RuntimeException("boom"));
        new OutboxMetrics(registry, outboxRepository);

        assertThat(lagGauge(registry).value()).isEqualTo(0.0);
    }

    private static Counter successCounter(SimpleMeterRegistry registry) {
        return registry.get("outbox.publish.total").tag("outcome", "success").counter();
    }

    private static Counter failureCounter(SimpleMeterRegistry registry) {
        return registry.get("outbox.publish.total").tag("outcome", "failure").counter();
    }

    private static Gauge lagGauge(SimpleMeterRegistry registry) {
        return registry.get("outbox.lag.seconds").gauge();
    }
}
