package io.github.wesleyosantos91.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "application.outbox.idempotency")
public record IdempotencyProperties(
        @DefaultValue("24h") Duration ttl,
        @DefaultValue("50ms") Duration conflictPollInterval,
        @DefaultValue("2s") Duration conflictWaitTimeout) {
}
