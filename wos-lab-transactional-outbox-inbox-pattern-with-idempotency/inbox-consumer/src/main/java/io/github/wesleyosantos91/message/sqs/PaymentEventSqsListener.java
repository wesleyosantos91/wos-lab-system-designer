package io.github.wesleyosantos91.message.sqs;

import io.awspring.cloud.sqs.annotation.SqsListener;
import io.github.wesleyosantos91.application.service.InboxMessageProcessorService;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventSqsListener {

    private final InboxMessageProcessorService processorService;

    public PaymentEventSqsListener(InboxMessageProcessorService processorService) {
        this.processorService = processorService;
    }

    @SqsListener("${application.inbox.consumer.queue-name:payment-events}")
    public void onPaymentEvent(OutboxEventEnvelope envelope) {
        processorService.process(envelope);
    }
}
