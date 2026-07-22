package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.gateway.http.ChargeResult;
import io.github.wesleyosantos91.gateway.http.PaymentGatewayClient;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class PaymentService {

    private final PaymentGatewayClient paymentGatewayClient;

    public PaymentService(PaymentGatewayClient paymentGatewayClient) {
        this.paymentGatewayClient = paymentGatewayClient;
    }

    public ChargeResult pay(String chargeId, BigDecimal amount) {
        return paymentGatewayClient.charge(chargeId, amount);
    }
}
