package io.github.wesleyosantos91.gateway.http;

import io.github.wesleyosantos91.domain.exception.PaymentGatewayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;

@Component
public class PaymentGatewayClient {

    private static final Logger log = LoggerFactory.getLogger(PaymentGatewayClient.class);

    private final RestClient paymentGatewayRestClient;

    public PaymentGatewayClient(RestClient paymentGatewayRestClient) {
        this.paymentGatewayRestClient = paymentGatewayRestClient;
    }

    @Retryable(includes = PaymentGatewayException.class, maxRetries = 4, delay = 200, multiplier = 2, jitter = 100, maxDelay = 3000)
    public ChargeResult charge(String chargeId, BigDecimal amount) {
        try {
            return paymentGatewayRestClient.post()
                    .uri("/v1/charges/{chargeId}", chargeId)
                    .body(new ChargeRequest(amount))
                    .retrieve()
                    .body(ChargeResult.class);
        } catch (RestClientResponseException e) {
            log.warn("Gateway respondeu {} para chargeId={}", e.getStatusCode(), chargeId);
            throw new PaymentGatewayException(
                    "Gateway respondeu " + e.getStatusCode() + " para chargeId=" + chargeId, e);
        } catch (ResourceAccessException e) {
            log.warn("Gateway inacessível para chargeId={}", chargeId);
            throw new PaymentGatewayException("Gateway inacessível para chargeId=" + chargeId, e);
        }
    }
}
