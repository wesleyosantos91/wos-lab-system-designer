package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.infrastructure.config.OutboxPublisherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

@Service
public class StuckLockRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(StuckLockRecoveryService.class);

    private final TransactionTemplate requiredTx;
    private final OutboxRepository outboxRepository;
    private final OutboxPublisherProperties properties;

    public StuckLockRecoveryService(
            TransactionTemplate requiredTx, OutboxRepository outboxRepository, OutboxPublisherProperties properties) {
        this.requiredTx = requiredTx;
        this.outboxRepository = outboxRepository;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${application.outbox.publisher.lock-recovery-interval:30s}")
    public void recoverStuckLocks() {
        Instant threshold = Instant.now().minus(properties.lockTimeout());
        int recovered = requiredTx.execute(status -> outboxRepository.recoverStuckLocks(threshold));
        if (recovered > 0) {
            log.warn("Recuperados {} eventos de outbox travados em PROCESSING além do lock timeout", recovered);
        }
    }
}
