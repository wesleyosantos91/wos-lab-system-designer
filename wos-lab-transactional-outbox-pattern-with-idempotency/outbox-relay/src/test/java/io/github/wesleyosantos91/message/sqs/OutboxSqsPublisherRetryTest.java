package io.github.wesleyosantos91.message.sqs;

import io.awspring.cloud.sqs.operations.SendResult;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import io.github.wesleyosantos91.application.service.OutboxEventAssembler;
import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import io.github.wesleyosantos91.shared.outbox.OutboxStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// usa um contexto Spring real (proxy AOP); self-invocation não intercepta @Retryable
@ExtendWith(MockitoExtension.class)
class OutboxSqsPublisherRetryTest {

    @Mock
    private SqsTemplate sqsTemplate;

    @Mock
    private OutboxEventAssembler eventAssembler;

    private AnnotationConfigApplicationContext context;

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void retriesOnTransientSdkExceptionAndEventuallySucceeds() {
        when(eventAssembler.toEnvelope(any())).thenReturn(sampleEnvelope());
        when(sqsTemplate.send(any()))
                .thenThrow(transientSdkException())
                .thenThrow(transientSdkException())
                .thenReturn(mock(SendResult.class));

        OutboxSqsPublisher publisher = bootPublisher();

        publisher.send(sampleRecord(), "payment-events");

        verify(sqsTemplate, times(3)).send(any());
    }

    @Test
    void doesNotRetryNonSdkExceptionsAndFailsFast() {
        when(eventAssembler.toEnvelope(any())).thenThrow(new IllegalStateException("payload inválido"));

        OutboxSqsPublisher publisher = bootPublisher();

        assertThatThrownBy(() -> publisher.send(sampleRecord(), "payment-events"))
                .isInstanceOf(IllegalStateException.class);

        verify(eventAssembler, times(1)).toEnvelope(any());
    }

    private OutboxSqsPublisher bootPublisher() {
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("sqsTemplate", sqsTemplate);
        context.getBeanFactory().registerSingleton("eventAssembler", eventAssembler);
        context.register(ResilienceTestConfig.class, OutboxSqsPublisher.class);
        context.refresh();
        return context.getBean(OutboxSqsPublisher.class);
    }

    private static software.amazon.awssdk.core.exception.SdkException transientSdkException() {
        return software.amazon.awssdk.core.exception.SdkException.builder().message("timeout transitório").build();
    }

    private static OutboxEventEnvelope sampleEnvelope() {
        return new OutboxEventEnvelope(UUID.randomUUID(), "PAYMENT_CREATED", 1, "PAYMENT", UUID.randomUUID(),
                Instant.now(), "corr", "cause", Map.of("amount", "10.00"));
    }

    private static OutboxRecord sampleRecord() {
        return new OutboxRecord(UUID.randomUUID(), "PAYMENT", UUID.randomUUID(), "PAYMENT_CREATED", 1,
                "{}", "{}", OutboxStatus.PROCESSING, 0, Instant.now(), Instant.now(), "corr", "cause", "trace");
    }

    @Configuration
    @EnableResilientMethods
    static class ResilienceTestConfig {
    }
}
