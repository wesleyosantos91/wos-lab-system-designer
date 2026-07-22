package io.github.wesleyosantos91.web.api.request;

import jakarta.validation.constraints.Min;

public record FaultConfigRequest(@Min(0) int failFirstAttempts) {
}
