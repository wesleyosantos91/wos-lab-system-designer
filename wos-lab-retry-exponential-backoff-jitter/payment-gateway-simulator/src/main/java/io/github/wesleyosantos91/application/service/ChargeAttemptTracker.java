package io.github.wesleyosantos91.application.service;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ChargeAttemptTracker {

    private final Map<String, Integer> faultsByChargeId = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> attemptsByChargeId = new ConcurrentHashMap<>();

    public void configureFault(String chargeId, int failFirstAttempts) {
        faultsByChargeId.put(chargeId, failFirstAttempts);
    }

    public int registerAttempt(String chargeId) {
        return attemptsByChargeId.computeIfAbsent(chargeId, id -> new AtomicInteger(0)).incrementAndGet();
    }

    public boolean shouldFail(String chargeId, int attempt) {
        return attempt <= faultsByChargeId.getOrDefault(chargeId, 0);
    }

    public void reset(String chargeId) {
        faultsByChargeId.remove(chargeId);
        attemptsByChargeId.remove(chargeId);
    }
}
