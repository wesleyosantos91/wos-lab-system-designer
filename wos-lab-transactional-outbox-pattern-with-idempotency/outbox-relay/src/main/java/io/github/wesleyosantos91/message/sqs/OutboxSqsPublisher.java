package io.github.wesleyosantos91.message.sqs;

import io.awspring.cloud.sqs.operations.SqsTemplate;
import io.github.wesleyosantos91.application.service.OutboxEventAssembler;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import io.github.wesleyosantos91.shared.event.OutboxMessageAttributeKeys;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;

@Component
public class OutboxSqsPublisher {

    private final SqsTemplate sqsTemplate;
    private final OutboxEventAssembler eventAssembler;

    public OutboxSqsPublisher(SqsTemplate sqsTemplate, OutboxEventAssembler eventAssembler) {
        this.sqsTemplate = sqsTemplate;
        this.eventAssembler = eventAssembler;
    }

    // retry só para SdkException (falha transitória); falhas de negócio propagam direto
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
}
