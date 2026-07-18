package io.github.wesleyosantos91.core.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SleepTest {

    @Test
    void sleepsForAtLeastTheRequestedDuration() {
        Instant before = Instant.now();

        Sleep.quietly(Duration.ofMillis(20));

        assertThat(Instant.now()).isAfterOrEqualTo(before.plusMillis(20));
    }

    @Test
    void wrapsInterruptedExceptionInIllegalStateExceptionAndRestoresInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> Sleep.quietly(Duration.ofMillis(50)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Interrompido");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
