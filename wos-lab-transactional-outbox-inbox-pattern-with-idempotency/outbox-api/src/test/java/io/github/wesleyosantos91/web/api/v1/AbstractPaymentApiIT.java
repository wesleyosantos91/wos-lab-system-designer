package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.TestcontainersConfiguration;
import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import io.github.wesleyosantos91.web.api.response.PaymentResponse;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
abstract class AbstractPaymentApiIT {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanDatabase() {
        jdbcTemplate.update("TRUNCATE TABLE tb_message_outbox, tb_payments, tb_idempotency");
    }

    protected CreatePaymentRequest samplePaymentRequest() {
        return new CreatePaymentRequest("PAY-IT-" + UUID.randomUUID(), "ACC-1001", "ACC-2001",
                new BigDecimal("150.75"), "BRL", "Pagamento de teste");
    }

    protected ResultActions postPayment(CreatePaymentRequest request, String idempotencyKey, String clientId) throws Exception {
        return mockMvc.perform(post("/v1/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", idempotencyKey)
                .header("X-Client-Id", clientId)
                .content(objectMapper.writeValueAsString(request)));
    }

    protected PaymentResponse readPaymentResponse(MvcResult result) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(), PaymentResponse.class);
    }

    protected int countRows(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }
}
