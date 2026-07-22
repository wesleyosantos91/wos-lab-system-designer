package io.github.wesleyosantos91.gateway.http;

public record ChargeResult(String chargeId, String status, int attempt) {
}
