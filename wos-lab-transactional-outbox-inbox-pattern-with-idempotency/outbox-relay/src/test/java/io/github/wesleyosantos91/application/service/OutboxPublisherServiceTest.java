package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.infrastructure.config.OutboxPublisherProperties;
import io.github.wesleyosantos91.infrastructure.metrics.OutboxMetrics;
import io.github.wesleyosantos91.message.sqs.OutboxSqsPublisher;
import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import io.github.wesleyosantos91.shared.outbox.OutboxStatus;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherServiceTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private OutboxSqsPublisher sqsPublisher;

    @Mock
    private OutboxMetrics outboxMetrics;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private final ObservationRegistry observationRegistry = ObservationRegistry.create();

    private OutboxPublisherService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        OutboxPublisherProperties properties = new OutboxPublisherProperties(
                true, "payment-events", "payment-events-dlq", 20, Duration.ofSeconds(5), 5,
                Duration.ofSeconds(30), Duration.ofMillis(1), Duration.ofSeconds(1), Duration.ofSeconds(30));
        service = new OutboxPublisherService(new TransactionTemplate(transactionManager), outboxRepository,
                sqsPublisher, properties, outboxMetrics, observationRegistry);
    }

    @Test
    void doesNothingWhenPublisherIsDisabled() {
        OutboxPublisherProperties disabled = new OutboxPublisherProperties(
                false, "payment-events", "payment-events-dlq", 20, Duration.ofSeconds(5), 5,
                Duration.ofSeconds(30), Duration.ofMillis(1), Duration.ofSeconds(1), Duration.ofSeconds(30));
        OutboxPublisherService disabledService = new OutboxPublisherService(new TransactionTemplate(transactionManager),
                outboxRepository, sqsPublisher, disabled, outboxMetrics, observationRegistry);

        disabledService.publishDueMessages();

        verifyNoInteractions(outboxRepository, sqsPublisher);
    }

    @Test
    void claimsAndPublishesWhenEnabled() {
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of());

        service.publishDueMessages();

        verify(outboxRepository).claimBatch(anyInt(), anyInt(), anyString());
    }

    @Test
    void marksMessagePublishedOnSuccess() {
        OutboxRecord record = sampleRecord();
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));

        service.publishBatch();

        verify(outboxRepository).markPublished(eq(record.id()), any(Instant.class));
        verify(outboxRepository, never()).markFailed(any(), any(), any());
        verify(outboxMetrics).recordPublished();
        verify(outboxMetrics, never()).recordFailed();
    }

    @Test
    void marksMessageFailedWithBackoffWhenPublishThrows() {
        OutboxRecord record = sampleRecord();
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));
        doThrow(new RuntimeException("boom")).when(sqsPublisher).send(any(), anyString());

        service.publishBatch();

        verify(outboxRepository).markFailed(eq(record.id()), eq("boom"), any(Instant.class));
        verify(outboxRepository, never()).markPublished(any(), any());
        verify(outboxMetrics).recordFailed();
        verify(outboxMetrics, never()).recordPublished();
        verify(sqsPublisher, never()).sendToDeadLetter(any(), any(), any());
        verify(outboxMetrics, never()).recordDeadLettered();
    }

    @Test
    void sendsToDeadLetterQueueWhenAttemptsExhaustMaxAttempts() {
        OutboxRecord record = sampleRecord(5);
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));
        doThrow(new RuntimeException("boom")).when(sqsPublisher).send(any(), anyString());

        service.publishBatch();

        verify(sqsPublisher).sendToDeadLetter(record, "payment-events-dlq", "boom");
        verify(outboxMetrics).recordDeadLettered();
    }

    @Test
    void swallowsFailureToSendToDeadLetterQueue() {
        OutboxRecord record = sampleRecord(5);
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));
        doThrow(new RuntimeException("boom")).when(sqsPublisher).send(any(), anyString());
        doThrow(new RuntimeException("dlq unavailable")).when(sqsPublisher)
                .sendToDeadLetter(any(), any(), any());

        service.publishBatch();

        verify(outboxRepository).markFailed(eq(record.id()), eq("boom"), any(Instant.class));
    }

    @Test
    void populatesMdcWithRecordCorrelationDuringPublishAndClearsItAfterwards() {
        OutboxRecord record = sampleRecord();
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));
        var observedCorrelationId = new String[1];
        var observedCausationId = new String[1];
        var observedTraceId = new String[1];
        var observedEventId = new String[1];
        doAnswer(invocation -> {
            observedCorrelationId[0] = MDC.get(MdcKeys.CORRELATION_ID);
            observedCausationId[0] = MDC.get(MdcKeys.CAUSATION_ID);
            observedTraceId[0] = MDC.get(MdcKeys.OUTBOX_TRACE_ID);
            observedEventId[0] = MDC.get(MdcKeys.OUTBOX_EVENT_ID);
            return null;
        }).when(sqsPublisher).send(any(), anyString());

        service.publishBatch();

        assertThat(observedCorrelationId[0]).isEqualTo(record.correlationId());
        assertThat(observedCausationId[0]).isEqualTo(record.causationId());
        assertThat(observedTraceId[0]).isEqualTo(record.traceId());
        assertThat(observedEventId[0]).isEqualTo(record.id().toString());
        assertThat(MDC.get(MdcKeys.CORRELATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.CAUSATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.OUTBOX_TRACE_ID)).isNull();
        assertThat(MDC.get(MdcKeys.OUTBOX_EVENT_ID)).isNull();
    }

    @Test
    void clearsMdcEvenWhenPublishThrows() {
        OutboxRecord record = sampleRecord();
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));
        doThrow(new RuntimeException("boom")).when(sqsPublisher).send(any(), anyString());

        service.publishBatch();

        assertThat(MDC.get(MdcKeys.CORRELATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.CAUSATION_ID)).isNull();
        assertThat(MDC.get(MdcKeys.OUTBOX_TRACE_ID)).isNull();
        assertThat(MDC.get(MdcKeys.OUTBOX_EVENT_ID)).isNull();
    }

    private static OutboxRecord sampleRecord() {
        return sampleRecord(0);
    }

    private static OutboxRecord sampleRecord(int attempts) {
        return new OutboxRecord(UUID.randomUUID(), "PAYMENT", UUID.randomUUID(), "PAYMENT_CREATED", 1,
                "{}", "{}", OutboxStatus.PROCESSING, attempts, Instant.now(), Instant.now(), "corr", "cause", "trace");
    }
}
