package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.AbstractInboxIT;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
class InboxMessageProcessorServiceIT extends AbstractInboxIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void processesAFreshPaymentCreatedEventAndPersistsItToTheInboxTable() {
        UUID eventId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        String correlationId = UUID.randomUUID().toString();
        OutboxEventEnvelope envelope = new OutboxEventEnvelope(
                eventId, "PAYMENT_CREATED", 1, "PAYMENT", aggregateId, Instant.now(),
                correlationId, UUID.randomUUID().toString(),
                Map.of("paymentId", aggregateId.toString(), "status", "PENDING"));

        sqsClient.sendMessage(SendMessageRequest.builder()
                .queueUrl(queueUrl)
                .messageBody(objectMapper.writeValueAsString(envelope))
                .build());

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM tb_message_inbox WHERE event_id = ?", Integer.class, eventId);
            assertThat(count).isEqualTo(1);
        });

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT aggregate_type, aggregate_id, event_type, correlation_id FROM tb_message_inbox WHERE event_id = ?",
                eventId);
        assertThat(row.get("aggregate_type")).isEqualTo("PAYMENT");
        assertThat(row.get("aggregate_id")).isEqualTo(aggregateId);
        assertThat(row.get("event_type")).isEqualTo("PAYMENT_CREATED");
        assertThat(row.get("correlation_id")).isEqualTo(correlationId);
    }

    @Test
    void ignoresADuplicateMessageCarryingTheSameEventId() {
        UUID eventId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        OutboxEventEnvelope envelope = new OutboxEventEnvelope(
                eventId, "PAYMENT_CREATED", 1, "PAYMENT", aggregateId, Instant.now(),
                UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                Map.of("paymentId", aggregateId.toString(), "status", "PENDING"));
        String body = objectMapper.writeValueAsString(envelope);

        sqsClient.sendMessage(SendMessageRequest.builder().queueUrl(queueUrl).messageBody(body).build());
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM tb_message_inbox WHERE event_id = ?", Integer.class, eventId);
            assertThat(count).isEqualTo(1);
        });

        sqsClient.sendMessage(SendMessageRequest.builder().queueUrl(queueUrl).messageBody(body).build());

        await().pollDelay(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM tb_message_inbox WHERE event_id = ?", Integer.class, eventId);
            assertThat(count).isEqualTo(1);
        });
    }
}
