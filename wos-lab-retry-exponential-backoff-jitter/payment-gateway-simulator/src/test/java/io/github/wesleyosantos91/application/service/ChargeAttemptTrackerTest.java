package io.github.wesleyosantos91.application.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChargeAttemptTrackerTest {

    private final ChargeAttemptTracker tracker = new ChargeAttemptTracker();

    @Test
    void neverFailsWhenNoFaultIsConfigured() {
        int attempt = tracker.registerAttempt("charge-1");

        assertThat(tracker.shouldFail("charge-1", attempt)).isFalse();
    }

    @Test
    void failsWhileAttemptIsWithinConfiguredFaultCountThenSucceeds() {
        tracker.configureFault("charge-2", 2);

        int firstAttempt = tracker.registerAttempt("charge-2");
        int secondAttempt = tracker.registerAttempt("charge-2");
        int thirdAttempt = tracker.registerAttempt("charge-2");

        assertThat(tracker.shouldFail("charge-2", firstAttempt)).isTrue();
        assertThat(tracker.shouldFail("charge-2", secondAttempt)).isTrue();
        assertThat(tracker.shouldFail("charge-2", thirdAttempt)).isFalse();
    }

    @Test
    void tracksAttemptsIndependentlyPerChargeId() {
        tracker.registerAttempt("charge-3");
        tracker.registerAttempt("charge-3");

        int firstAttemptOfOtherCharge = tracker.registerAttempt("charge-4");

        assertThat(firstAttemptOfOtherCharge).isEqualTo(1);
    }

    @Test
    void resetClearsFaultConfigAndAttemptCount() {
        tracker.configureFault("charge-5", 3);
        tracker.registerAttempt("charge-5");

        tracker.reset("charge-5");

        int attemptAfterReset = tracker.registerAttempt("charge-5");
        assertThat(attemptAfterReset).isEqualTo(1);
        assertThat(tracker.shouldFail("charge-5", attemptAfterReset)).isFalse();
    }
}
