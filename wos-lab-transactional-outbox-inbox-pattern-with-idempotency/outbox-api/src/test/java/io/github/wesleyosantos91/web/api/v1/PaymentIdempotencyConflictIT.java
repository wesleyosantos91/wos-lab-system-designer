package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.core.type.TypeReference;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentIdempotencyConflictIT extends AbstractPaymentApiIT {

    @Test
    void returnsConflictWhenSameKeyIsReusedWithDifferentPayload() throws Exception {
        CreatePaymentRequest firstRequest = samplePaymentRequest();
        postPayment(firstRequest, "idem-key-3", "client-test").andExpect(status().isCreated());

        CreatePaymentRequest divergentRequest = new CreatePaymentRequest(
                firstRequest.externalReference(), firstRequest.payerAccountId(), firstRequest.payeeAccountId(),
                new BigDecimal("999.99"), firstRequest.currency(), firstRequest.description());

        MvcResult conflictResult = postPayment(divergentRequest, "idem-key-3", "client-test")
                .andExpect(status().isConflict())
                .andReturn();

        Map<String, Object> body = objectMapper.readValue(
                conflictResult.getResponse().getContentAsString(), new TypeReference<>() {
                });
        assertThat(body.get("type")).isEqualTo("https://example.com/problems/idempotency-key-reused");
        assertThat(body.get("title")).isEqualTo("Idempotency-Key reutilizada");
        assertThat(body.get("status")).isEqualTo(409);
        assertThat(body.get("instance")).isEqualTo("/v1/payments");

        assertThat(countRows("tb_idempotency")).isEqualTo(1);
        assertThat(countRows("tb_payments")).isEqualTo(1);
        assertThat(countRows("tb_message_outbox")).isEqualTo(1);
    }
}
