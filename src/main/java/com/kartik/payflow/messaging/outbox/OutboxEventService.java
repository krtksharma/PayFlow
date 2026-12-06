
package com.kartik.payflow.messaging.outbox;

import com.kartik.payflow.messaging.outbox.OutboxEvent;
import com.kartik.payflow.payment.domain.Payment;
import com.kartik.payflow.messaging.outbox.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OutboxEventService {

    private final OutboxEventRepository outboxEventRepository;

    public OutboxEventService(
            OutboxEventRepository outboxEventRepository) {
        this.outboxEventRepository = outboxEventRepository;
    }

    public void recordPaymentUpdated(Payment payment) {

        UUID eventId = UUID.randomUUID();

        String jsonPayload = createPaymentPayload(payment, eventId);

        OutboxEvent outboxEvent = new OutboxEvent(
                eventId,
                "PAYMENT",
                payment.getId(),
                "PAYMENT_UPDATED",
                jsonPayload,
                Instant.now()
        );

        outboxEventRepository.save(outboxEvent);
    }

    @Transactional(readOnly = true)
    public List<OutboxEvent> getPendingEvents() {
        return outboxEventRepository
                .findTop100ByStatusOrderByCreatedAtAsc("PENDING");
    }

    @Transactional
    public void markPublished(UUID eventId) {

        OutboxEvent event = outboxEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException(
                        "Outbox event not found: " + eventId
                ));

        event.markPublished(Instant.now());
    }

    private String createPaymentPayload(
            Payment payment,
            UUID eventId) {

        return "{"
                + "\"eventId\":\"" + eventId + "\","
                + "\"paymentId\":\"" + payment.getId() + "\","
                + "\"amount\":" + payment.getAmount().toPlainString() + ","
                + "\"currency\":\"" + escapeJson(payment.getCurrency()) + "\","
                + "\"status\":\"" + payment.getStatus().name() + "\","
                + "\"createdAt\":\"" + payment.getCreatedAt() + "\""
                + "}";
    }

    private String escapeJson(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }
}
