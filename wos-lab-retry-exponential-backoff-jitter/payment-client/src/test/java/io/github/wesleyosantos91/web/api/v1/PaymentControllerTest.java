package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.domain.exception.PaymentGatewayException;
import io.github.wesleyosantos91.gateway.http.ChargeResult;
import io.github.wesleyosantos91.gateway.http.PaymentGatewayClient;
import io.github.wesleyosantos91.web.api.request.PaymentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PaymentGatewayClient paymentGatewayClient;

    @Test
    void returnsOkWithGatewayResultWhenChargeSucceeds() throws Exception {
        when(paymentGatewayClient.charge(eq("charge-1"), any(BigDecimal.class)))
                .thenReturn(new ChargeResult("charge-1", "APPROVED", 2));

        mockMvc.perform(post("/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PaymentRequest("charge-1", new BigDecimal("150.75")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.attempt").value(2));
    }

    @Test
    void returnsServiceUnavailableWhenGatewayRetriesAreExhausted() throws Exception {
        when(paymentGatewayClient.charge(eq("charge-2"), any(BigDecimal.class)))
                .thenThrow(new PaymentGatewayException("gateway indisponível", new RuntimeException()));

        mockMvc.perform(post("/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PaymentRequest("charge-2", new BigDecimal("150.75")))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.title").value("Gateway de pagamento indisponível"));
    }

    @Test
    void returnsBadRequestWhenPayloadFailsValidation() throws Exception {
        mockMvc.perform(post("/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PaymentRequest("", BigDecimal.ZERO))))
                .andExpect(status().isBadRequest());
    }
}
