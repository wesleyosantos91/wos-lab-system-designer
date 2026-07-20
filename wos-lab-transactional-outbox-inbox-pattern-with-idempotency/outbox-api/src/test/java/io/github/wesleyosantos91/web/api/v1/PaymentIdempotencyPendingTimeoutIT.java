package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.TestcontainersConfiguration;
import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
        "application.outbox.idempotency.conflict-wait-timeout=300ms",
        "application.outbox.idempotency.conflict-poll-interval=50ms"
})
@AutoConfigureMockMvc
class PaymentIdempotencyPendingTimeoutIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanDatabase() {
        jdbcTemplate.update("TRUNCATE TABLE tb_message_outbox, tb_payments, tb_idempotency");
    }

    @Test
    void returnsServiceUnavailableWhenIdempotencyRecordStaysProcessing() throws Exception {
        String clientId = "client-test";
        String idempotencyKey = "idem-key-stuck";
        Instant now = Instant.now();
        jdbcTemplate.update("""
                INSERT INTO tb_idempotency
                    (id, client_id, operation, idempotency_key, request_hash, status, created_at, updated_at, expires_at)
                VALUES (?, ?, 'CREATE_PAYMENT', ?, ?, 'PROCESSING', ?, ?, ?)
                """, UUID.randomUUID(), clientId, idempotencyKey, "a".repeat(64),
                Timestamp.from(now), Timestamp.from(now), Timestamp.from(now.plusSeconds(86400)));

        CreatePaymentRequest request = new CreatePaymentRequest("PAY-IT-" + UUID.randomUUID(), "ACC-1001", "ACC-2001",
                new BigDecimal("150.75"), "BRL", "Pagamento de teste");

        mockMvc.perform(post("/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", idempotencyKey)
                        .header("X-Client-Id", clientId)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "2"));
    }
}
