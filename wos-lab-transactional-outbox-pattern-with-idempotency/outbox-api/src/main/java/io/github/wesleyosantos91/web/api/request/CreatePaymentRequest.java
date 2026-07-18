package io.github.wesleyosantos91.web.api.request;

import io.github.wesleyosantos91.core.validation.ValidCurrencyCode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreatePaymentRequest(
        @NotBlank String externalReference,
        @NotBlank String payerAccountId,
        @NotBlank String payeeAccountId,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
        @NotBlank @ValidCurrencyCode String currency,
        @Size(max = 255) String description) {
}
