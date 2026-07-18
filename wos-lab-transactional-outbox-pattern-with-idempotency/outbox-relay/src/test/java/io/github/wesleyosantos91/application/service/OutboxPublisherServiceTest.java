package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.infrastructure.config.OutboxPublisherProperties;
import io.github.wesleyosantos91.message.sqs.OutboxSqsPublisher;
import io.github.wesleyosantos91.shared.outbox.OutboxStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private OutboxPublisherService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        OutboxPublisherProperties properties = new OutboxPublisherProperties(
                true, "payment-events", 20, Duration.ofSeconds(5), 5,
                Duration.ofSeconds(30), Duration.ofMillis(1), Duration.ofSeconds(1));
        service = new OutboxPublisherService(
                new TransactionTemplate(transactionManager), outboxRepository, sqsPublisher, properties);
    }

    @Test
    void doesNothingWhenPublisherIsDisabled() {
        OutboxPublisherProperties disabled = new OutboxPublisherProperties(
                false, "payment-events", 20, Duration.ofSeconds(5), 5,
                Duration.ofSeconds(30), Duration.ofMillis(1), Duration.ofSeconds(1));
        OutboxPublisherService disabledService = new OutboxPublisherService(
                new TransactionTemplate(transactionManager), outboxRepository, sqsPublisher, disabled);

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
    }

    @Test
    void marksMessageFailedWithBackoffWhenPublishThrows() {
        OutboxRecord record = sampleRecord();
        when(outboxRepository.claimBatch(anyInt(), anyInt(), anyString())).thenReturn(List.of(record));
        doThrow(new RuntimeException("boom")).when(sqsPublisher).send(any(), anyString());

        service.publishBatch();

        verify(outboxRepository).markFailed(eq(record.id()), eq("boom"), any(Instant.class));
        verify(outboxRepository, never()).markPublished(any(), any());
    }

    private static OutboxRecord sampleRecord() {
        return new OutboxRecord(UUID.randomUUID(), "PAYMENT", UUID.randomUUID(), "PAYMENT_CREATED", 1,
                "{}", "{}", OutboxStatus.PROCESSING, 0, Instant.now(), Instant.now(), "corr", "cause", "trace");
    }
}
