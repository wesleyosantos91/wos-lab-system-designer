package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.infrastructure.config.OutboxPublisherProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StuckLockRecoveryServiceTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    private StuckLockRecoveryService service;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        OutboxPublisherProperties properties = new OutboxPublisherProperties(
                true, "payment-events", "payment-events-dlq", 20, Duration.ofSeconds(5), 5,
                Duration.ofSeconds(30), Duration.ofMillis(1), Duration.ofSeconds(1), Duration.ofSeconds(30));
        service = new StuckLockRecoveryService(new TransactionTemplate(transactionManager), outboxRepository, properties);
    }

    @Test
    void recoversLocksOlderThanTheConfiguredLockTimeout() {
        when(outboxRepository.recoverStuckLocks(any())).thenReturn(2);

        service.recoverStuckLocks();

        ArgumentCaptor<Instant> thresholdCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(outboxRepository).recoverStuckLocks(thresholdCaptor.capture());
        assertThat(thresholdCaptor.getValue()).isBefore(Instant.now().minus(Duration.ofSeconds(29)));
    }

    @Test
    void doesNothingElseWhenNoLocksAreStuck() {
        when(outboxRepository.recoverStuckLocks(any())).thenReturn(0);

        service.recoverStuckLocks();

        verify(outboxRepository).recoverStuckLocks(any());
    }
}
