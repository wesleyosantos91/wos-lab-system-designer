package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.model.InboxMessage;
import io.github.wesleyosantos91.domain.repository.InboxRepository;
import io.github.wesleyosantos91.infrastructure.metrics.InboxMetrics;
import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboxMessageProcessorServiceTest {

    @Mock
    private InboxRepository inboxRepository;

    @Mock
    private InboxMetrics inboxMetrics;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private InboxMessageProcessorService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        service = new InboxMessageProcessorService(new TransactionTemplate(transactionManager),
                inboxRepository, inboxMetrics, JsonMapper.builder().build());
    }

    @Test
    void recordsProcessedMetricAndInsertsWhenEventIsFresh() {
        when(inboxRepository.insertIfAbsent(any())).thenReturn(true);
        OutboxEventEnvelope envelope = sampleEnvelope();

        service.process(envelope);

        verify(inboxRepository).insertIfAbsent(any(InboxMessage.class));
        verify(inboxMetrics).recordProcessed(envelope.occurredAt());
        verify(inboxMetrics, never()).recordDuplicate();
    }

    @Test
    void recordsDuplicateMetricWhenEventWasAlreadyProcessed() {
        when(inboxRepository.insertIfAbsent(any())).thenReturn(false);
        OutboxEventEnvelope envelope = sampleEnvelope();

        service.process(envelope);

        verify(inboxMetrics).recordDuplicate();
        verify(inboxMetrics, never()).recordProcessed(any());
    }

    @Test
    void mapsEnvelopeFieldsIntoTheInboxMessage() {
        when(inboxRepository.insertIfAbsent(any())).thenReturn(true);
        OutboxEventEnvelope envelope = sampleEnvelope();

        service.process(envelope);

        var captor = org.mockito.ArgumentCaptor.forClass(InboxMessage.class);
        verify(inboxRepository).insertIfAbsent(captor.capture());
        InboxMessage message = captor.getValue();
        assertThat(message.eventId()).isEqualTo(envelope.eventId());
        assertThat(message.aggregateType()).isEqualTo(envelope.aggregateType());
        assertThat(message.aggregateId()).isEqualTo(envelope.aggregateId());
        assertThat(message.eventType()).isEqualTo(envelope.eventType());
        assertThat(message.eventVersion()).isEqualTo(envelope.eventVersion());
        assertThat(message.correlationId()).isEqualTo(envelope.correlationId());
        assertThat(message.causationId()).isEqualTo(envelope.causationId());
        assertThat(message.occurredAt()).isEqualTo(envelope.occurredAt());
        assertThat(message.payloadJson()).contains("paymentId");
    }

    @Test
    void populatesMdcDuringProcessingAndClearsItAfterwards() {
        OutboxEventEnvelope envelope = sampleEnvelope();
        var observedCorrelationId = new String[1];
        var observedCausationId = new String[1];
        var observedEventId = new String[1];
        doAnswer(invocation -> {
            observedCorrelationId[0] = MDC.get(MdcKeys.CORRELATION_ID);
            observedCausationId[0] = MDC.get(MdcKeys.CAUSATION_ID);
            observedEventId[0] = MDC.get(MdcKeys.OUTBOX_EVENT_ID);
            return true;
        }).when(inboxRepository).insertIfAbsent(any());

        service.process(envelope);

        assertThat(observedCorrelationId[0]).isEqualTo(envelope.correlationId());
        assertThat(observedCausationId[0]).isEqualTo(envelope.causationId());
        assertThat(observedEventId[0]).isEqualTo(envelope.eventId().toString());
        assertThat(MDC.get(MdcKeys.CORRELATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.CAUSATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.OUTBOX_EVENT_ID)).isNull();
    }

    private static OutboxEventEnvelope sampleEnvelope() {
        return new OutboxEventEnvelope(
                UUID.randomUUID(),
                "PAYMENT_CREATED",
                1,
                "PAYMENT",
                UUID.randomUUID(),
                Instant.now(),
                "corr-1",
                "cause-1",
                Map.of("paymentId", UUID.randomUUID().toString(), "status", "PENDING"));
    }
}
