package io.github.wesleyosantos91.web.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record ChargeRequest(@NotNull @Positive BigDecimal amount) {
}
