package io.github.wesleyosantos91.core.util;

import java.time.Duration;

public final class Sleep {

    private Sleep() {
    }

    public static void quietly(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrompido durante espera", e);
        }
    }
}
