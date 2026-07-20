package io.github.wesleyosantos91.application.command;

import java.math.BigDecimal;

public record CreatePaymentCommand(
        String clientId,
        String idempotencyKey,
        String externalReference,
        String payerAccountId,
        String payeeAccountId,
        BigDecimal amount,
        String currency,
        String description) {
}
