package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.TestcontainersConfiguration;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import({TestcontainersConfiguration.class, PaymentTransactionRollbackIT.FailingOutboxRepositoryTestConfig.class})
@SpringBootTest
@AutoConfigureMockMvc
class PaymentTransactionRollbackIT {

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
    void rollsBackEverythingWhenOutboxInsertFailsAfterPaymentInsert() throws Exception {
        CreatePaymentRequest request = new CreatePaymentRequest("PAY-IT-" + UUID.randomUUID(), "ACC-1001", "ACC-2001",
                new BigDecimal("150.75"), "BRL", "Pagamento de teste");

        mockMvc.perform(post("/v1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "idem-key-rollback")
                        .header("X-Client-Id", "client-test")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());

        assertThat(countRows("tb_idempotency")).isZero();
        assertThat(countRows("tb_payments")).isZero();
        assertThat(countRows("tb_message_outbox")).isZero();
    }

    private int countRows(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    @TestConfiguration
    static class FailingOutboxRepositoryTestConfig {

        @Bean
        @Primary
        OutboxRepository failingOutboxRepository() {
            return message -> {
                throw new RuntimeException("Simulated outbox insert failure for test");
            };
        }
    }
}
