package com.kartik.payflow.messaging.outbox;

import com.kartik.payflow.messaging.kafka.producer.PaymentEventProducer;

import com.kartik.payflow.messaging.outbox.OutboxEvent;
import com.kartik.payflow.messaging.outbox.OutboxEventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutionException;

@Component
public class OutboxPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventService outboxEventService;
    private final PaymentEventProducer paymentEventProducer;

    public OutboxPublisher(
            OutboxEventService outboxEventService,
            PaymentEventProducer paymentEventProducer) {
        this.outboxEventService = outboxEventService;
        this.paymentEventProducer = paymentEventProducer;
    }

    @Scheduled(fixedDelayString = "${payflow.outbox.poll-interval:5000}")
    public void publishPendingEvents() {

        List<OutboxEvent> pendingEvents =
                outboxEventService.getPendingEvents();

        for (OutboxEvent event : pendingEvents) {
            try {
                paymentEventProducer.publish(
                        event.getAggregateId().toString(),
                        event.getPayload(),
                        event.getId().toString()
                ).get();

                outboxEventService.markPublished(event.getId());

                log.info(
                        "Published outbox event {} for aggregate {}",
                        event.getId(),
                        event.getAggregateId()
                );

            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();

                log.warn(
                        "Outbox publishing was interrupted. Event {} remains pending.",
                        event.getId()
                );

                return;

            } catch (ExecutionException | RuntimeException exception) {
                log.error(
                        "Failed to publish outbox event {}. It will be retried.",
                        event.getId(),
                        exception
                );
            }
        }
    }
}