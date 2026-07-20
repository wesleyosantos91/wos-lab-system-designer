package io.github.wesleyosantos91.application.dto;

import io.github.wesleyosantos91.domain.model.Payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResult(
        UUID paymentId,
        String externalReference,
        String payerAccountId,
        String payeeAccountId,
        BigDecimal amount,
        String currency,
        String status,
        String description,
        Instant createdAt) {

    public static PaymentResult from(Payment payment) {
        return new PaymentResult(
                payment.id(),
                payment.externalReference(),
                payment.payerAccountId(),
                payment.payeeAccountId(),
                payment.amount(),
                payment.currency().getCurrencyCode(),
                payment.status().name(),
                payment.description(),
                payment.createdAt());
    }
}
