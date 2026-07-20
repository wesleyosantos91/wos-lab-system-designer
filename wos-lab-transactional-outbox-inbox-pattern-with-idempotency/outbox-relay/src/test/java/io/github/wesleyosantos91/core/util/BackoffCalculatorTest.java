package io.github.wesleyosantos91.core.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class BackoffCalculatorTest {

    @Test
    void capsExponentialDelayAtMaximum() {
        Instant now = Instant.now();
        Instant nextAvailableAt = BackoffCalculator.nextAvailableAt(10, Duration.ofSeconds(1), Duration.ofSeconds(5), now);

        assertThat(nextAvailableAt).isAfter(now.plusSeconds(5).minusMillis(1));
        assertThat(nextAvailableAt).isBefore(now.plusSeconds(5).plusSeconds(2));
    }

    @Test
    void growsExponentiallyWithAttemptsBeforeHittingTheCap() {
        Instant now = Instant.now();
        Instant firstAttempt = BackoffCalculator.nextAvailableAt(0, Duration.ofSeconds(1), Duration.ofMinutes(5), now);
        Instant secondAttempt = BackoffCalculator.nextAvailableAt(1, Duration.ofSeconds(1), Duration.ofMinutes(5), now);

        assertThat(secondAttempt).isAfter(firstAttempt);
    }
}
