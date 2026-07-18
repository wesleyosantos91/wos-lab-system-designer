package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import io.github.wesleyosantos91.web.api.response.PaymentResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentCreationHappyPathIT extends AbstractPaymentApiIT {

    @Test
    void createsExactlyOneRowInEachTableOnFirstRequest() throws Exception {
        CreatePaymentRequest request = samplePaymentRequest();

        MvcResult result = postPayment(request, "idem-key-1", "client-test")
                .andExpect(status().isCreated())
                .andReturn();

        PaymentResponse response = readPaymentResponse(result);
        assertThat(response.externalReference()).isEqualTo(request.externalReference());
        assertThat(countRows("tb_idempotency")).isEqualTo(1);
        assertThat(countRows("tb_payments")).isEqualTo(1);
        assertThat(countRows("tb_message_outbox")).isEqualTo(1);
    }
}
