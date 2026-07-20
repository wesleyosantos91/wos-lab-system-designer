package io.github.wesleyosantos91.core.util;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

public final class BackoffCalculator {

    private BackoffCalculator() {
    }

    public static Instant nextAvailableAt(int attempts, Duration base, Duration max, Instant now) {
        long exponentialMillis = (long) (base.toMillis() * Math.pow(2, attempts));
        long cappedMillis = Math.min(exponentialMillis, max.toMillis());
        long jitterBoundMillis = Math.max(1, cappedMillis / 4);
        long jitterMillis = ThreadLocalRandom.current().nextLong(jitterBoundMillis);
        return now.plusMillis(cappedMillis + jitterMillis);
    }
}
