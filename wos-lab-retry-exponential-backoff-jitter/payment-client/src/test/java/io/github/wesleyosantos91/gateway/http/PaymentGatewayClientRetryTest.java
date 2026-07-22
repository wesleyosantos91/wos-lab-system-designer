package io.github.wesleyosantos91.gateway.http;

import io.github.wesleyosantos91.domain.exception.PaymentGatewayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PaymentGatewayClientRetryTest {

    private static final String GATEWAY_URL = "http://payment-gateway.test";

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void retriesOnGatewayFailureAndEventuallySucceeds() {
        RestClient.Builder builder = RestClient.builder().baseUrl(GATEWAY_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(GATEWAY_URL + "/v1/charges/charge-1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(GATEWAY_URL + "/v1/charges/charge-1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(GATEWAY_URL + "/v1/charges/charge-1"))
                .andRespond(withSuccess("""
                        {"chargeId":"charge-1","status":"APPROVED","attempt":3}
                        """, MediaType.APPLICATION_JSON));

        PaymentGatewayClient client = bootClient(builder.build());

        ChargeResult result = client.charge("charge-1", new BigDecimal("100.00"));

        assertThat(result.status()).isEqualTo("APPROVED");
        assertThat(result.attempt()).isEqualTo(3);
        server.verify();
    }

    @Test
    void exhaustsRetriesAndThrowsWhenGatewayNeverRecovers() {
        RestClient.Builder builder = RestClient.builder().baseUrl(GATEWAY_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        for (int attempt = 0; attempt < 5; attempt++) {
            server.expect(requestTo(GATEWAY_URL + "/v1/charges/charge-2"))
                    .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }

        PaymentGatewayClient client = bootClient(builder.build());

        assertThatThrownBy(() -> client.charge("charge-2", new BigDecimal("100.00")))
                .isInstanceOf(PaymentGatewayException.class);

        server.verify();
    }

    @Test
    void translatesConnectionFailureIntoPaymentGatewayException() {
        RestClient restClient = RestClient.builder().baseUrl("http://localhost:1").build();
        PaymentGatewayClient client = new PaymentGatewayClient(restClient);

        assertThatThrownBy(() -> client.charge("charge-3", new BigDecimal("10.00")))
                .isInstanceOf(PaymentGatewayException.class)
                .hasMessageContaining("inacessível");
    }

    private PaymentGatewayClient bootClient(RestClient restClient) {
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("paymentGatewayRestClient", restClient);
        context.register(ResilienceTestConfig.class, PaymentGatewayClient.class);
        context.refresh();
        return context.getBean(PaymentGatewayClient.class);
    }

    @Configuration
    @EnableResilientMethods
    static class ResilienceTestConfig {
    }
}
