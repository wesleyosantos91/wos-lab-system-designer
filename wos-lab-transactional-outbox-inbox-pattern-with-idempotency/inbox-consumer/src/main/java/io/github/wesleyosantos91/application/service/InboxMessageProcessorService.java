package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.model.InboxMessage;
import io.github.wesleyosantos91.domain.repository.InboxRepository;
import io.github.wesleyosantos91.infrastructure.metrics.InboxMetrics;
import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

@Service
public class InboxMessageProcessorService {

    private static final Logger log = LoggerFactory.getLogger(InboxMessageProcessorService.class);

    private final TransactionTemplate requiredTx;
    private final InboxRepository inboxRepository;
    private final InboxMetrics inboxMetrics;
    private final ObjectMapper objectMapper;

    public InboxMessageProcessorService(
            TransactionTemplate requiredTx,
            InboxRepository inboxRepository,
            InboxMetrics inboxMetrics,
            ObjectMapper objectMapper) {
        this.requiredTx = requiredTx;
        this.inboxRepository = inboxRepository;
        this.inboxMetrics = inboxMetrics;
        this.objectMapper = objectMapper;
    }

    public void process(OutboxEventEnvelope envelope) {
        try {
            MDC.put(MdcKeys.CORRELATION_ID, envelope.correlationId());
            MDC.put(MdcKeys.CAUSATION_ID, envelope.causationId());
            MDC.put(MdcKeys.OUTBOX_EVENT_ID, envelope.eventId().toString());

            InboxMessage message = toInboxMessage(envelope);
            boolean inserted = requiredTx.execute(status -> inboxRepository.insertIfAbsent(message));

            if (inserted) {
                inboxMetrics.recordProcessed(envelope.occurredAt());
                log.info("Evento de inbox processado eventType={} aggregateId={}",
                        envelope.eventType(), envelope.aggregateId());
            } else {
                inboxMetrics.recordDuplicate();
                log.info("Evento de inbox duplicado ignorado eventType={} eventId={}",
                        envelope.eventType(), envelope.eventId());
            }
        } finally {
            MDC.remove(MdcKeys.CORRELATION_ID);
            MDC.remove(MdcKeys.CAUSATION_ID);
            MDC.remove(MdcKeys.OUTBOX_EVENT_ID);
        }
    }

    private InboxMessage toInboxMessage(OutboxEventEnvelope envelope) {
        return new InboxMessage(
                UUID.randomUUID(),
                envelope.eventId(),
                envelope.aggregateType(),
                envelope.aggregateId(),
                envelope.eventType(),
                envelope.eventVersion(),
                objectMapper.writeValueAsString(envelope.payload()),
                envelope.correlationId(),
                envelope.causationId(),
                envelope.occurredAt(),
                Instant.now());
    }
}
