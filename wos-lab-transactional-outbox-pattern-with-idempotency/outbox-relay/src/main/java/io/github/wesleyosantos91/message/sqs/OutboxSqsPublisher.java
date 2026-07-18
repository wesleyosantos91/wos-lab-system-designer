package io.github.wesleyosantos91.message.sqs;

import io.awspring.cloud.sqs.operations.SqsTemplate;
import io.github.wesleyosantos91.application.service.OutboxEventAssembler;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import io.github.wesleyosantos91.shared.event.OutboxMessageAttributeKeys;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class OutboxSqsPublisher {

    private final SqsTemplate sqsTemplate;
    private final OutboxEventAssembler eventAssembler;

    public OutboxSqsPublisher(SqsTemplate sqsTemplate, OutboxEventAssembler eventAssembler) {
        this.sqsTemplate = sqsTemplate;
        this.eventAssembler = eventAssembler;
    }

    @Retryable(includes = SdkException.class, maxRetries = 3, delay = 200, multiplier = 2, jitter = 50, maxDelay = 2000)
    public void send(OutboxRecord record, String queueName) {
        OutboxEventEnvelope envelope = eventAssembler.toEnvelope(record);
        sqsTemplate.send(to -> to
                .queue(queueName)
                .payload(envelope)
                .header(OutboxMessageAttributeKeys.EVENT_TYPE, record.eventType())
                .header(OutboxMessageAttributeKeys.EVENT_VERSION, String.valueOf(record.eventVersion()))
                .header(OutboxMessageAttributeKeys.CORRELATION_ID, record.correlationId())
                .header(OutboxMessageAttributeKeys.CONTENT_TYPE, "application/json"));
    }

    public void sendToDeadLetter(OutboxRecord record, String deadLetterQueueName, String failureReason) {
        sqsTemplate.send(to -> to
                .queue(deadLetterQueueName)
                .payload(deadLetterPayload(record, failureReason))
                .header(OutboxMessageAttributeKeys.EVENT_TYPE, record.eventType())
                .header(OutboxMessageAttributeKeys.EVENT_VERSION, String.valueOf(record.eventVersion()))
                .header(OutboxMessageAttributeKeys.CORRELATION_ID, record.correlationId())
                .header(OutboxMessageAttributeKeys.CONTENT_TYPE, "application/json"));
    }

    private static Map<String, Object> deadLetterPayload(OutboxRecord record, String failureReason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", record.id().toString());
        payload.put("aggregateType", record.aggregateType());
        payload.put("aggregateId", record.aggregateId().toString());
        payload.put("eventType", record.eventType());
        payload.put("eventVersion", record.eventVersion());
        payload.put("attempts", record.attempts());
        payload.put("correlationId", record.correlationId());
        payload.put("causationId", record.causationId());
        payload.put("traceId", record.traceId());
        payload.put("failureReason", failureReason == null ? "" : failureReason);
        payload.put("rawPayload", record.payloadJson());
        return payload;
    }
}
