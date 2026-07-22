package io.github.wesleyosantos91.web.api.response;

public record PaymentResponse(String chargeId, String status, int attempt) {
}
