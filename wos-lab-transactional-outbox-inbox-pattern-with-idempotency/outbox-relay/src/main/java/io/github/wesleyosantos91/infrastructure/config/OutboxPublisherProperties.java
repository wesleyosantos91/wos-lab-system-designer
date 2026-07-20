package io.github.wesleyosantos91.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "application.outbox.publisher")
public record OutboxPublisherProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("payment-events") String queueName,
        @DefaultValue("payment-events-dlq") String deadLetterQueueName,
        @DefaultValue("20") int batchSize,
        @DefaultValue("5s") Duration fixedDelay,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("30s") Duration lockTimeout,
        @DefaultValue("1s") Duration backoffBase,
        @DefaultValue("5m") Duration backoffMax,
        @DefaultValue("30s") Duration lockRecoveryInterval) {
}
