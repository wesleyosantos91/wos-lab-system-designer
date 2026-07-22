package io.github.wesleyosantos91.web.api.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PaymentRequest(@NotBlank String chargeId, @NotNull @Positive BigDecimal amount) {
}
