package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentValidationIT extends AbstractPaymentApiIT {

    @Test
    void returnsBadRequestWhenPayloadFailsValidation() throws Exception {
        CreatePaymentRequest invalidRequest = new CreatePaymentRequest(
                "", "ACC-1001", "ACC-2001", new BigDecimal("150.75"), "INVALID", "Pagamento de teste");

        postPayment(invalidRequest, "idem-key-validation", "client-test")
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsBadRequestWhenClientIdHeaderIsMissing() throws Exception {
        CreatePaymentRequest request = samplePaymentRequest();

        mockMvc.perform(post("/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "idem-key-missing-header")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
