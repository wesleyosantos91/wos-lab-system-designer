package io.github.wesleyosantos91.application.service;

import tools.jackson.databind.ObjectMapper;
import io.github.wesleyosantos91.application.command.CreatePaymentCommand;
import io.github.wesleyosantos91.application.dto.PaymentResult;
import io.github.wesleyosantos91.domain.exception.IdempotencyPendingTimeoutException;
import io.github.wesleyosantos91.domain.model.IdempotencyRecord;
import io.github.wesleyosantos91.domain.model.IdempotencyStatus;
import io.github.wesleyosantos91.domain.model.OutboxMessage;
import io.github.wesleyosantos91.domain.model.Payment;
import io.github.wesleyosantos91.domain.repository.IdempotencyRepository;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.domain.repository.PaymentRepository;
import io.github.wesleyosantos91.infrastructure.config.IdempotencyProperties;
import io.github.wesleyosantos91.infrastructure.metrics.PaymentMetrics;
import io.github.wesleyosantos91.shared.correlation.CorrelationContext;
import io.github.wesleyosantos91.shared.correlation.MdcKeys;
import io.github.wesleyosantos91.shared.event.AggregateType;
import io.github.wesleyosantos91.shared.event.PaymentEventType;
import io.github.wesleyosantos91.core.util.CanonicalJsonHasher;
import io.github.wesleyosantos91.core.util.JsonCodec;
import io.github.wesleyosantos91.core.util.Sleep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String OPERATION = "CREATE_PAYMENT";

    private final TransactionTemplate requiredTx;
    private final TransactionTemplate nestedTx;
    private final IdempotencyRepository idempotencyRepository;
    private final PaymentRepository paymentRepository;
    private final OutboxRepository outboxRepository;
    private final IdempotencyProperties properties;
    private final ObjectMapper objectMapper;
    private final PaymentMetrics paymentMetrics;

    public PaymentService(
            @Qualifier("requiredTransactionTemplate") TransactionTemplate requiredTx,
            @Qualifier("nestedTransactionTemplate") TransactionTemplate nestedTx,
            IdempotencyRepository idempotencyRepository,
            PaymentRepository paymentRepository,
            OutboxRepository outboxRepository,
            IdempotencyProperties properties,
            ObjectMapper objectMapper,
            PaymentMetrics paymentMetrics) {
        this.requiredTx = requiredTx;
        this.nestedTx = nestedTx;
        this.idempotencyRepository = idempotencyRepository;
        this.paymentRepository = paymentRepository;
        this.outboxRepository = outboxRepository;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.paymentMetrics = paymentMetrics;
    }

    @ConcurrencyLimit(limitString = "${application.outbox.payment.concurrency-limit:50}")
    public IdempotencyOutcome createPayment(CreatePaymentCommand command) {
        String requestHash = CanonicalJsonHasher.sha256Hex(canonicalPayload(command));
        try {
            IdempotencyOutcome.Fresh outcome = requiredTx.execute(status -> processFresh(command, requestHash));
            paymentMetrics.recordFresh();
            log.info("Pagamento criado externalReference={} clientId={}",
                    command.externalReference(), command.clientId());
            return outcome;
        } catch (IdempotencyInsertConflictException conflict) {
            log.debug("Idempotency-Key já em uso, resolvendo conflito clientId={} idempotencyKey={}",
                    command.clientId(), command.idempotencyKey());
            return resolveConflict(command, requestHash);
        }
    }

    private IdempotencyOutcome.Fresh processFresh(CreatePaymentCommand command, String requestHash) {
        UUID idempotencyId = UUID.randomUUID();
        Instant now = Instant.now();
        IdempotencyRecord record = IdempotencyRecord.processing(idempotencyId, command.clientId(), OPERATION,
                command.idempotencyKey(), requestHash, now, now.plus(properties.ttl()));

        try {
            nestedTx.execute(nestedStatus -> {
                idempotencyRepository.insert(record);
                return null;
            });
        } catch (DataIntegrityViolationException e) {
            throw new IdempotencyInsertConflictException(e);
        }

        Payment payment = Payment.createNew(UUID.randomUUID(), idempotencyId, command.externalReference(),
                command.payerAccountId(), command.payeeAccountId(), command.amount(),
                Currency.getInstance(command.currency()), command.description(), now);
        paymentRepository.insert(payment);

        outboxRepository.insert(buildOutboxMessage(payment, now));

        PaymentResult result = PaymentResult.from(payment);
        String responseBodyJson = JsonCodec.writeValueAsString(objectMapper, result);
        idempotencyRepository.markCompleted(idempotencyId, payment.id(), 201, responseBodyJson, Instant.now());

        return new IdempotencyOutcome.Fresh(result, 201);
    }

    private IdempotencyOutcome resolveConflict(CreatePaymentCommand command, String requestHash) {
        Instant deadline = Instant.now().plus(properties.conflictWaitTimeout());
        while (true) {
            Optional<IdempotencyRecord> existing = idempotencyRepository.findByClientOperationKey(
                    command.clientId(), OPERATION, command.idempotencyKey());
            if (existing.isPresent() && existing.get().status() == IdempotencyStatus.COMPLETED) {
                IdempotencyRecord winner = existing.get();
                PaymentResult result = JsonCodec.readValue(objectMapper, winner.responseBody(), PaymentResult.class);
                if (winner.requestHash().equals(requestHash)) {
                    paymentMetrics.recordReplayed();
                    log.info("Resposta de pagamento replayed clientId={} idempotencyKey={}",
                            command.clientId(), command.idempotencyKey());
                    return new IdempotencyOutcome.Replayed(result, winner.httpStatus());
                }
                paymentMetrics.recordConflicted();
                log.warn("Idempotency-Key reutilizada com payload divergente clientId={} idempotencyKey={}",
                        command.clientId(), command.idempotencyKey());
                return new IdempotencyOutcome.Conflicted(command.clientId(), OPERATION, command.idempotencyKey());
            }
            if (Instant.now().isAfter(deadline)) {
                log.warn("Timeout aguardando resolução de idempotência clientId={} idempotencyKey={}",
                        command.clientId(), command.idempotencyKey());
                throw new IdempotencyPendingTimeoutException(command.clientId(), OPERATION, command.idempotencyKey());
            }
            Sleep.quietly(properties.conflictPollInterval());
        }
    }

    private OutboxMessage buildOutboxMessage(Payment payment, Instant now) {
        CorrelationContext correlation = CorrelationContext.newRoot(MDC.get(MdcKeys.CORRELATION_ID));
        String payloadJson = JsonCodec.writeValueAsString(objectMapper, Map.of(
                "paymentId", payment.id().toString(),
                "externalReference", payment.externalReference(),
                "payerAccountId", payment.payerAccountId(),
                "payeeAccountId", payment.payeeAccountId(),
                "amount", payment.amount(),
                "currency", payment.currency().getCurrencyCode(),
                "status", payment.status().name()));
        String headersJson = JsonCodec.writeValueAsString(
                objectMapper, Map.of("contentType", "application/json", "schemaVersion", "1"));
        return OutboxMessage.pending(UUID.randomUUID(), AggregateType.PAYMENT.name(), payment.id(),
                PaymentEventType.PAYMENT_CREATED.name(), 1, payloadJson, headersJson, now,
                correlation.correlationId(), correlation.causationId(), correlation.traceId());
    }

    private record CanonicalPaymentPayload(
            String externalReference,
            String payerAccountId,
            String payeeAccountId,
            BigDecimal amount,
            String currency,
            String description) {
    }

    private static CanonicalPaymentPayload canonicalPayload(CreatePaymentCommand command) {
        return new CanonicalPaymentPayload(command.externalReference(), command.payerAccountId(),
                command.payeeAccountId(), command.amount(), command.currency(), command.description());
    }
}
