package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.core.util.BackoffCalculator;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.infrastructure.config.InstanceIdProvider;
import io.github.wesleyosantos91.infrastructure.config.OutboxPublisherProperties;
import io.github.wesleyosantos91.message.sqs.OutboxSqsPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private final String instanceId;

    public OutboxPublisherService(
            TransactionTemplate requiredTx,
            OutboxRepository outboxRepository,
            OutboxSqsPublisher sqsPublisher,
            OutboxPublisherProperties properties) {
        this.requiredTx = requiredTx;
        this.outboxRepository = outboxRepository;
        this.sqsPublisher = sqsPublisher;
        this.properties = properties;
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
        List<OutboxRecord> claimed = requiredTx.execute(status ->
                outboxRepository.claimBatch(properties.batchSize(), properties.maxAttempts(), instanceId));

        for (OutboxRecord record : claimed) {
            try {
                sqsPublisher.send(record, properties.queueName());
                requiredTx.executeWithoutResult(status -> outboxRepository.markPublished(record.id(), Instant.now()));
            } catch (Exception e) {
                Instant nextAvailableAt = BackoffCalculator.nextAvailableAt(
                        record.attempts(), properties.backoffBase(), properties.backoffMax(), Instant.now());
                requiredTx.executeWithoutResult(status ->
                        outboxRepository.markFailed(record.id(), e.getMessage(), nextAvailableAt));
                log.warn("Falha ao publicar evento de outbox id={} eventType={} attempt={}: {}",
                        record.id(), record.eventType(), record.attempts(), e.getMessage());
            }
        }
    }
}
