package io.github.wesleyosantos91.web.api.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        String externalReference,
        String payerAccountId,
        String payeeAccountId,
        BigDecimal amount,
        String currency,
        String status,
        String description,
        Instant createdAt) {
}
