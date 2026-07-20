package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.DotEnv;
import io.github.wesleyosantos91.TestcontainersConfiguration;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.CreateQueueResponse;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Testcontainers
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "application.outbox.publisher.enabled=false")
class OutboxPublisherServiceIT {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherServiceIT.class);
    private static final String QUEUE_NAME = "payment-events";
    private static final String DEAD_LETTER_QUEUE_NAME = "payment-events-dlq";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Container
    static LocalStackContainer localstack = createLocalStackContainer();

    private static LocalStackContainer createLocalStackContainer() {
        Optional<String> authToken = DotEnv.get("LOCALSTACK_AUTH_TOKEN");
        if (authToken.isPresent()) {
            log.info("LOCALSTACK_AUTH_TOKEN encontrado no .env — subindo LocalStack Pro para o teste de integração");
            return new LocalStackContainer(DockerImageName.parse("localstack/localstack-pro:latest"))
                    .withEnv("LOCALSTACK_AUTH_TOKEN", authToken.get())
                    .withServices("sqs");
        }
        log.info("LOCALSTACK_AUTH_TOKEN não encontrado no .env — usando LocalStack community para o teste de integração");
        return new LocalStackContainer(DockerImageName.parse("localstack/localstack:latest")).withServices("sqs");
    }

    private static SqsClient sqsClient;
    private static String queueUrl;
    private static String deadLetterQueueUrl;

    @DynamicPropertySource
    static void awsProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.aws.sqs.endpoint", () -> localstack.getEndpoint().toString());
        registry.add("spring.cloud.aws.region.static", localstack::getRegion);
        registry.add("spring.cloud.aws.credentials.access-key", localstack::getAccessKey);
        registry.add("spring.cloud.aws.credentials.secret-key", localstack::getSecretKey);
    }

    @BeforeAll
    static void createQueue() {
        sqsClient = SqsClient.builder()
                .endpointOverride(localstack.getEndpoint())
                .region(Region.of(localstack.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(localstack.getAccessKey(), localstack.getSecretKey())))
                .build();
        CreateQueueResponse response = sqsClient.createQueue(
                CreateQueueRequest.builder().queueName(QUEUE_NAME).build());
        queueUrl = response.queueUrl();
        deadLetterQueueUrl = sqsClient.createQueue(
                CreateQueueRequest.builder().queueName(DEAD_LETTER_QUEUE_NAME).build()).queueUrl();
    }

    @AfterAll
    static void closeClient() {
        sqsClient.close();
    }

    @Autowired
    private OutboxPublisherService outboxPublisherService;

    @Autowired
    private StuckLockRecoveryService stuckLockRecoveryService;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void publishesRealisticPaymentCreatedEventAndPreservesEnvelopeFields() {
        UUID outboxId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        String externalReference = "PAY-" + UUID.randomUUID();
        String correlationId = UUID.randomUUID().toString();
        Instant now = Instant.now();

        Map<String, Object> payload = Map.of(
                "paymentId", paymentId.toString(),
                "externalReference", externalReference,
                "payerAccountId", "ACC-1001",
                "payeeAccountId", "ACC-2001",
                "amount", new BigDecimal("1250.99"),
                "currency", "BRL",
                "status", "PENDING");
        insertOutboxRow(outboxId, paymentId, "PAYMENT_CREATED", payload,
                Map.of("contentType", "application/json", "schemaVersion", "1"),
                correlationId, correlationId, now);

        awaitPublished(outboxId);

        Message message = awaitSqsMessageForEvent(outboxId);
        Map<String, Object> envelope = readJson(message.body());

        assertThat(envelope.get("eventId")).isEqualTo(outboxId.toString());
        assertThat(envelope.get("eventType")).isEqualTo("PAYMENT_CREATED");
        assertThat(envelope.get("aggregateType")).isEqualTo("PAYMENT");
        assertThat(envelope.get("aggregateId")).isEqualTo(paymentId.toString());
        assertThat(envelope.get("correlationId")).isEqualTo(correlationId);

        @SuppressWarnings("unchecked")
        Map<String, Object> receivedPayload = (Map<String, Object>) envelope.get("payload");
        assertThat(receivedPayload)
                .containsEntry("paymentId", paymentId.toString())
                .containsEntry("externalReference", externalReference)
                .containsEntry("payerAccountId", "ACC-1001")
                .containsEntry("payeeAccountId", "ACC-2001")
                .containsEntry("currency", "BRL")
                .containsEntry("status", "PENDING");
        assertThat(new BigDecimal(receivedPayload.get("amount").toString()))
                .isEqualByComparingTo("1250.99");

        assertThat(message.messageAttributes()).containsKeys("eventType", "eventVersion", "correlationId", "contentType");
        assertThat(message.messageAttributes().get("eventType").stringValue()).isEqualTo("PAYMENT_CREATED");
        assertThat(message.messageAttributes().get("correlationId").stringValue()).isEqualTo(correlationId);
    }

    @Test
    void publishesAWholeBatchOfPendingPaymentsInOneCycle() {
        int batchSize = 5;
        List<UUID> outboxIds = new ArrayList<>();
        List<String> externalReferences = new ArrayList<>();

        for (int i = 0; i < batchSize; i++) {
            UUID outboxId = UUID.randomUUID();
            UUID paymentId = UUID.randomUUID();
            String externalReference = "PAY-BATCH-" + i + "-" + UUID.randomUUID();
            outboxIds.add(outboxId);
            externalReferences.add(externalReference);

            Map<String, Object> payload = Map.of(
                    "paymentId", paymentId.toString(),
                    "externalReference", externalReference,
                    "payerAccountId", "ACC-%04d".formatted(1000 + i),
                    "payeeAccountId", "ACC-%04d".formatted(2000 + i),
                    "amount", new BigDecimal("100.00").add(BigDecimal.valueOf(i)),
                    "currency", "BRL",
                    "status", "PENDING");
            insertOutboxRow(outboxId, paymentId, "PAYMENT_CREATED", payload,
                    Map.of("contentType", "application/json", "schemaVersion", "1"),
                    UUID.randomUUID().toString(), UUID.randomUUID().toString(), Instant.now());
        }

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            outboxPublisherService.publishBatch();
            Integer publishedCount = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM tb_message_outbox WHERE id = ANY(?) AND status = 'PUBLISHED'",
                    Integer.class, (Object) outboxIds.toArray(new UUID[0]));
            assertThat(publishedCount).isEqualTo(batchSize);
        });

        List<String> receivedExternalReferences = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            var response = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(10)
                    .waitTimeSeconds(2)
                    .build());
            for (Message message : response.messages()) {
                Map<String, Object> envelope = readJson(message.body());
                @SuppressWarnings("unchecked")
                Map<String, Object> payload = (Map<String, Object>) envelope.get("payload");
                Object externalReference = payload.get("externalReference");
                if (externalReference != null && externalReferences.contains(externalReference)
                        && !receivedExternalReferences.contains(externalReference)) {
                    receivedExternalReferences.add((String) externalReference);
                }
            }
            assertThat(receivedExternalReferences).containsExactlyInAnyOrderElementsOf(externalReferences);
        });
    }

    @Test
    void marksOutboxMessageFailedWithBackoffWhenPayloadCannotBeAssembled() {
        UUID outboxId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        Instant now = Instant.now();
        jdbcTemplate.update("""
                INSERT INTO tb_message_outbox
                    (id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                     status, attempts, occurred_at, available_at, correlation_id, causation_id, trace_id)
                VALUES (?, 'PAYMENT', ?, 'PAYMENT_CREATED', 1, CAST('"not-a-map"' AS JSONB), CAST('{}' AS JSONB),
                        'PENDING', 0, ?, ?, 'corr-test', 'cause-test', 'trace-test')
                """, outboxId, aggregateId, Timestamp.from(now), Timestamp.from(now));

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            outboxPublisherService.publishBatch();
            String status = jdbcTemplate.queryForObject(
                    "SELECT status FROM tb_message_outbox WHERE id = ?", String.class, outboxId);
            assertThat(status).isEqualTo("FAILED");
        });

        Instant availableAt = jdbcTemplate.queryForObject(
                "SELECT available_at FROM tb_message_outbox WHERE id = ?",
                (rs, rowNum) -> rs.getTimestamp("available_at").toInstant(), outboxId);
        assertThat(availableAt).isAfter(now);

        String lastError = jdbcTemplate.queryForObject(
                "SELECT last_error FROM tb_message_outbox WHERE id = ?", String.class, outboxId);
        assertThat(lastError).isNotBlank();
    }

    @Test
    void sendsPermanentlyFailedMessageToTheDeadLetterQueue() {
        UUID outboxId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        Instant now = Instant.now();
        jdbcTemplate.update("""
                INSERT INTO tb_message_outbox
                    (id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                     status, attempts, occurred_at, available_at, correlation_id, causation_id, trace_id)
                VALUES (?, 'PAYMENT', ?, 'PAYMENT_CREATED', 1, CAST('"not-a-map"' AS JSONB), CAST('{}' AS JSONB),
                        'PENDING', 4, ?, ?, 'corr-dlq', 'cause-dlq', 'trace-dlq')
                """, outboxId, aggregateId, Timestamp.from(now), Timestamp.from(now));

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            outboxPublisherService.publishBatch();
            String status = jdbcTemplate.queryForObject(
                    "SELECT status FROM tb_message_outbox WHERE id = ?", String.class, outboxId);
            assertThat(status).isEqualTo("FAILED");
        });

        Message dlqMessage = awaitDeadLetterMessageForEvent(outboxId);
        Map<String, Object> dlqPayload = readJson(dlqMessage.body());
        assertThat(dlqPayload.get("eventId")).isEqualTo(outboxId.toString());
        assertThat(dlqPayload.get("aggregateId")).isEqualTo(aggregateId.toString());
        assertThat(dlqPayload.get("attempts")).isEqualTo(5);
        assertThat(dlqPayload.get("correlationId")).isEqualTo("corr-dlq");
        assertThat((String) dlqPayload.get("failureReason")).isNotBlank();
        assertThat(dlqPayload.get("rawPayload")).isEqualTo("\"not-a-map\"");
    }

    private Message awaitDeadLetterMessageForEvent(UUID eventId) {
        List<Message> found = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            var response = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                    .queueUrl(deadLetterQueueUrl)
                    .maxNumberOfMessages(10)
                    .waitTimeSeconds(2)
                    .build());
            found.clear();
            response.messages().stream()
                    .filter(message -> eventId.toString().equals(readJson(message.body()).get("eventId")))
                    .findFirst()
                    .ifPresent(found::add);
            assertThat(found).isNotEmpty();
        });
        return found.get(0);
    }

    @Test
    void recoversAndRepublishesAMessageStuckInProcessingPastTheLockTimeout() {
        UUID outboxId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        Instant now = Instant.now();
        Instant staleLockedAt = now.minus(Duration.ofMinutes(5));
        Map<String, Object> payload = Map.of(
                "paymentId", UUID.randomUUID().toString(),
                "externalReference", "PAY-STUCK-" + UUID.randomUUID(),
                "payerAccountId", "ACC-1001",
                "payeeAccountId", "ACC-2001",
                "amount", new BigDecimal("42.00"),
                "currency", "BRL",
                "status", "PENDING");
        jdbcTemplate.update("""
                INSERT INTO tb_message_outbox
                    (id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                     status, attempts, occurred_at, available_at, locked_at, locked_by,
                     correlation_id, causation_id, trace_id)
                VALUES (?, 'PAYMENT', ?, 'PAYMENT_CREATED', 1, CAST(? AS JSONB), CAST('{}' AS JSONB),
                        'PROCESSING', 1, ?, ?, ?, 'crashed-instance', 'corr-stuck', 'cause-stuck', 'trace-stuck')
                """, outboxId, aggregateId, writeJson(payload),
                Timestamp.from(now), Timestamp.from(now), Timestamp.from(staleLockedAt));

        stuckLockRecoveryService.recoverStuckLocks();

        String statusAfterRecovery = jdbcTemplate.queryForObject(
                "SELECT status FROM tb_message_outbox WHERE id = ?", String.class, outboxId);
        assertThat(statusAfterRecovery).isEqualTo("PENDING");

        awaitPublished(outboxId);
    }

    @Test
    void twoConcurrentPublisherCallsNeverPublishTheSameOutboxRowTwice() throws Exception {
        int rowCount = 20;
        List<UUID> outboxIds = new ArrayList<>();
        for (int i = 0; i < rowCount; i++) {
            UUID outboxId = UUID.randomUUID();
            outboxIds.add(outboxId);
            insertOutboxRow(outboxId, UUID.randomUUID(), "PAYMENT_CREATED",
                    Map.of("paymentId", UUID.randomUUID().toString()), Map.of(),
                    UUID.randomUUID().toString(), UUID.randomUUID().toString(), Instant.now());
        }

        int threadCount = 2;
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int attempt = 0; attempt < 30; attempt++) {
                    outboxPublisherService.publishBatch();
                }
            }));
        }
        readyLatch.await();
        startLatch.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        executor.shutdown();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            Integer publishedCount = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM tb_message_outbox WHERE id = ANY(?) AND status = 'PUBLISHED'",
                    Integer.class, (Object) outboxIds.toArray(new UUID[0]));
            assertThat(publishedCount).isEqualTo(rowCount);
        });

        List<String> receivedEventIds = drainMatchingSqsMessages(outboxIds);
        assertThat(receivedEventIds).hasSize(rowCount).doesNotHaveDuplicates();
    }

    private List<String> drainMatchingSqsMessages(List<UUID> outboxIds) {
        List<String> matchingIds = outboxIds.stream().map(UUID::toString).toList();
        List<String> received = new ArrayList<>();
        int consecutiveEmptyPolls = 0;
        while (consecutiveEmptyPolls < 3) {
            var response = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(10)
                    .waitTimeSeconds(2)
                    .build());
            if (response.messages().isEmpty()) {
                consecutiveEmptyPolls++;
                continue;
            }
            consecutiveEmptyPolls = 0;
            for (Message message : response.messages()) {
                Map<String, Object> envelope = readJson(message.body());
                String eventId = (String) envelope.get("eventId");
                if (matchingIds.contains(eventId)) {
                    received.add(eventId);
                }
                sqsClient.deleteMessage(DeleteMessageRequest.builder()
                        .queueUrl(queueUrl)
                        .receiptHandle(message.receiptHandle())
                        .build());
            }
        }
        return received;
    }

    @Test
    void oldestPendingOrFailedOccurredAtReflectsARealPendingRow() {
        UUID outboxId = UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        Instant occurredAt = Instant.now().minus(Duration.ofMinutes(10));
        insertOutboxRow(outboxId, aggregateId, "PAYMENT_CREATED",
                Map.of("paymentId", UUID.randomUUID().toString()), Map.of(),
                UUID.randomUUID().toString(), UUID.randomUUID().toString(), occurredAt);

        Optional<Instant> oldest = outboxRepository.oldestPendingOrFailedOccurredAt();

        assertThat(oldest).isPresent();
        assertThat(oldest.get()).isBeforeOrEqualTo(occurredAt.plusSeconds(1));
    }

    private void insertOutboxRow(
            UUID outboxId,
            UUID aggregateId,
            String eventType,
            Map<String, Object> payload,
            Map<String, Object> headers,
            String correlationId,
            String causationId,
            Instant now) {
        jdbcTemplate.update("""
                INSERT INTO tb_message_outbox
                    (id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                     status, attempts, occurred_at, available_at, correlation_id, causation_id, trace_id)
                VALUES (?, 'PAYMENT', ?, ?, 1, CAST(? AS JSONB), CAST(? AS JSONB),
                        'PENDING', 0, ?, ?, ?, ?, ?)
                """, outboxId, aggregateId, eventType, writeJson(payload), writeJson(headers),
                Timestamp.from(now), Timestamp.from(now), correlationId, causationId, UUID.randomUUID().toString());
    }

    private void awaitPublished(UUID outboxId) {
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            outboxPublisherService.publishBatch();
            String status = jdbcTemplate.queryForObject(
                    "SELECT status FROM tb_message_outbox WHERE id = ?", String.class, outboxId);
            assertThat(status).isEqualTo("PUBLISHED");
        });
    }

    private Message awaitSqsMessageForEvent(UUID eventId) {
        List<Message> found = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            var response = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(10)
                    .messageAttributeNames("All")
                    .waitTimeSeconds(2)
                    .build());
            found.clear();
            response.messages().stream()
                    .filter(message -> eventId.toString().equals(readJson(message.body()).get("eventId")))
                    .findFirst()
                    .ifPresent(found::add);
            assertThat(found).isNotEmpty();
        });
        return found.get(0);
    }

    private static String writeJson(Object value) {
        return JSON.writeValueAsString(value);
    }

    private static Map<String, Object> readJson(String json) {
        return JSON.readValue(json, Map.class);
    }
}
