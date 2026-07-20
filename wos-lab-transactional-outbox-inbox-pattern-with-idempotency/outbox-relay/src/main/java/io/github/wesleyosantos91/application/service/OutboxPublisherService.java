package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.core.util.BackoffCalculator;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.infrastructure.config.InstanceIdProvider;
import io.github.wesleyosantos91.infrastructure.config.OutboxPublisherProperties;
import io.github.wesleyosantos91.infrastructure.metrics.OutboxMetrics;
import io.github.wesleyosantos91.message.sqs.OutboxSqsPublisher;
import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

@Service
public class OutboxPublisherService {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherService.class);

    private final TransactionTemplate requiredTx;
    private final OutboxRepository outboxRepository;
    private final OutboxSqsPublisher sqsPublisher;
    private final OutboxPublisherProperties properties;
    private final OutboxMetrics outboxMetrics;
    private final ObservationRegistry observationRegistry;
    private final String instanceId;

    public OutboxPublisherService(
            TransactionTemplate requiredTx,
            OutboxRepository outboxRepository,
            OutboxSqsPublisher sqsPublisher,
            OutboxPublisherProperties properties,
            OutboxMetrics outboxMetrics,
            ObservationRegistry observationRegistry) {
        this.requiredTx = requiredTx;
        this.outboxRepository = outboxRepository;
        this.sqsPublisher = sqsPublisher;
        this.properties = properties;
        this.outboxMetrics = outboxMetrics;
        this.observationRegistry = observationRegistry;
        this.instanceId = InstanceIdProvider.resolve();
    }

    @Scheduled(fixedDelayString = "${application.outbox.publisher.fixed-delay:5s}")
    public void publishDueMessages() {
        if (!properties.enabled()) {
            return;
        }
        publishBatch();
    }

    public void publishBatch() {
        Observation.createNotStarted("outbox.publish.batch", observationRegistry).observe(this::claimAndPublish);
    }

    private void claimAndPublish() {
        List<OutboxRecord> claimed = requiredTx.execute(status ->
                outboxRepository.claimBatch(properties.batchSize(), properties.maxAttempts(), instanceId));

        for (OutboxRecord record : claimed) {
            publishOne(record);
        }
    }

    private void publishOne(OutboxRecord record) {
        try {
            MDC.put(MdcKeys.CORRELATION_ID, record.correlationId());
            MDC.put(MdcKeys.CAUSATION_ID, record.causationId());
            MDC.put(MdcKeys.OUTBOX_TRACE_ID, record.traceId());
            MDC.put(MdcKeys.OUTBOX_EVENT_ID, record.id().toString());

            sqsPublisher.send(record, properties.queueName());
            requiredTx.executeWithoutResult(status -> outboxRepository.markPublished(record.id(), Instant.now()));
            outboxMetrics.recordPublished();
            log.info("Evento de outbox publicado eventType={} attempt={}", record.eventType(), record.attempts());
        } catch (Exception e) {
            Instant nextAvailableAt = BackoffCalculator.nextAvailableAt(
                    record.attempts(), properties.backoffBase(), properties.backoffMax(), Instant.now());
            requiredTx.executeWithoutResult(status ->
                    outboxRepository.markFailed(record.id(), e.getMessage(), nextAvailableAt));
            outboxMetrics.recordFailed();
            log.warn("Falha ao publicar evento de outbox eventType={} attempt={}: {}",
                    record.eventType(), record.attempts(), e.getMessage());
            if (record.attempts() >= properties.maxAttempts()) {
                sendToDeadLetter(record, e.getMessage());
            }
        } finally {
            MDC.remove(MdcKeys.CORRELATION_ID);
            MDC.remove(MdcKeys.CAUSATION_ID);
            MDC.remove(MdcKeys.OUTBOX_TRACE_ID);
            MDC.remove(MdcKeys.OUTBOX_EVENT_ID);
        }
    }

    private void sendToDeadLetter(OutboxRecord record, String failureReason) {
        try {
            sqsPublisher.sendToDeadLetter(record, properties.deadLetterQueueName(), failureReason);
            outboxMetrics.recordDeadLettered();
            log.warn("Evento de outbox esgotou as tentativas e foi enviado para a DLQ eventType={} attempts={}",
                    record.eventType(), record.attempts());
        } catch (Exception dlqException) {
            log.error("Falha ao enviar evento de outbox para a DLQ eventType={} attempts={}: {}",
                    record.eventType(), record.attempts(), dlqException.getMessage());
        }
    }
}
