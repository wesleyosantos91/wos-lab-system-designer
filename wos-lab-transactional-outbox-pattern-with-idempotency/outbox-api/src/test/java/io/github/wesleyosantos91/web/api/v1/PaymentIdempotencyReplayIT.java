package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentIdempotencyReplayIT extends AbstractPaymentApiIT {

    @Test
    void replaysStoredResponseOnRetryWithSameKeyAndSamePayload() throws Exception {
        CreatePaymentRequest request = samplePaymentRequest();

        MvcResult first = postPayment(request, "idem-key-2", "client-test")
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult retry = postPayment(request, "idem-key-2", "client-test")
                .andExpect(status().isCreated())
                .andReturn();

        assertThat(retry.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
        assertThat(countRows("tb_idempotency")).isEqualTo(1);
        assertThat(countRows("tb_payments")).isEqualTo(1);
        assertThat(countRows("tb_message_outbox")).isEqualTo(1);
    }
}
