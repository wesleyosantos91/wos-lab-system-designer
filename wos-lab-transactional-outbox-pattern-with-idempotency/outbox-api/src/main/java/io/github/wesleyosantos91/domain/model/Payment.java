package io.github.wesleyosantos91.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

public record Payment(
        UUID id,
        UUID idempotencyId,
        String externalReference,
        String payerAccountId,
        String payeeAccountId,
        BigDecimal amount,
        Currency currency,
        PaymentStatus status,
        String description,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    public static Payment createNew(
            UUID id,
            UUID idempotencyId,
            String externalReference,
            String payerAccountId,
            String payeeAccountId,
            BigDecimal amount,
            Currency currency,
            String description,
            Instant now) {
        return new Payment(id, idempotencyId, externalReference, payerAccountId, payeeAccountId,
                amount, currency, PaymentStatus.PENDING, description, 0L, now, now);
    }
}
