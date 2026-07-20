package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.application.dto.PaymentResult;

public sealed interface IdempotencyOutcome
        permits IdempotencyOutcome.Fresh, IdempotencyOutcome.Replayed, IdempotencyOutcome.Conflicted {

    record Fresh(PaymentResult result, int httpStatus) implements IdempotencyOutcome {
    }

    record Replayed(PaymentResult result, int httpStatus) implements IdempotencyOutcome {
    }

    record Conflicted(String clientId, String operation, String idempotencyKey) implements IdempotencyOutcome {
    }
}
