package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.web.api.request.ChargeRequest;
import io.github.wesleyosantos91.web.api.request.FaultConfigRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ChargeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void approvesChargeWhenNoFaultIsConfigured() throws Exception {
        mockMvc.perform(post("/v1/charges/{chargeId}", "charge-approved")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChargeRequest(new BigDecimal("100.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.attempt").value(1));
    }

    @Test
    void failsFirstConfiguredAttemptsThenApproves() throws Exception {
        String chargeId = "charge-flaky";
        mockMvc.perform(put("/v1/charges/{chargeId}/fault", chargeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new FaultConfigRequest(2))))
                .andExpect(status().isNoContent());

        ChargeRequest chargeRequest = new ChargeRequest(new BigDecimal("50.00"));

        mockMvc.perform(post("/v1/charges/{chargeId}", chargeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(chargeRequest)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.attempt").value(1));

        mockMvc.perform(post("/v1/charges/{chargeId}", chargeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(chargeRequest)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.attempt").value(2));

        mockMvc.perform(post("/v1/charges/{chargeId}", chargeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(chargeRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.attempt").value(3));
    }

    @Test
    void rejectsChargeWithNonPositiveAmount() throws Exception {
        mockMvc.perform(post("/v1/charges/{chargeId}", "charge-invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChargeRequest(BigDecimal.ZERO))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resetClearsAttemptHistory() throws Exception {
        String chargeId = "charge-reset";
        mockMvc.perform(post("/v1/charges/{chargeId}", chargeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChargeRequest(new BigDecimal("10.00")))))
                .andExpect(jsonPath("$.attempt").value(1));

        mockMvc.perform(delete("/v1/charges/{chargeId}", chargeId))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/v1/charges/{chargeId}", chargeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChargeRequest(new BigDecimal("10.00")))))
                .andExpect(jsonPath("$.attempt").value(1));
    }
}
