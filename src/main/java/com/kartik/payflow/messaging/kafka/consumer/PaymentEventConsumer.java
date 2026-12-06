package com.kartik.payflow.messaging.kafka.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kartik.payflow.messaging.kafka.application.ProcessedKafkaEventService;
import com.kartik.payflow.messaging.kafka.persistence.PaymentEventHistoryRepository;
import com.kartik.payflow.payment.domain.PaymentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@Component
public class PaymentEventConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(PaymentEventConsumer.class);

    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final ProcessedKafkaEventService processedEventService;
    private final PaymentEventHistoryRepository historyRepository;

    public PaymentEventConsumer(
            ProcessedKafkaEventService processedEventService,
            PaymentEventHistoryRepository historyRepository) {
        this.processedEventService = processedEventService;
        this.historyRepository = historyRepository;
    }

    @Transactional
    @KafkaListener(
            topics = "payment-events",
            groupId = "payflow-payment-events"
    )
    public void consumePaymentEvent(String eventPayload) {

        try {
            JsonNode payload = objectMapper.readTree(eventPayload);

            if (payload == null || !payload.isObject()) {
                throw new IllegalArgumentException(
                        "Kafka payment event must be a JSON object"
                );
            }

            UUID eventId = parseUuid(payload, "eventId");
            UUID paymentId = parseUuid(payload, "paymentId");

            JsonNode amountNode = payload.get("amount");
            if (amountNode == null || !amountNode.isNumber()) {
                throw new IllegalArgumentException(
                        "Kafka payment event has an invalid amount"
                );
            }

            BigDecimal amount = amountNode.decimalValue();
            if (amount.signum() <= 0) {
                throw new IllegalArgumentException(
                        "Kafka payment event amount must be positive"
                );
            }

            String currency = requiredText(payload, "currency");
            if (!currency.matches("[A-Z]{3}")) {
                throw new IllegalArgumentException(
                        "Kafka payment event has an invalid currency"
                );
            }

            PaymentStatus status;
            try {
                status = PaymentStatus.valueOf(
                        requiredText(payload, "status")
                );
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                        "Kafka payment event has an invalid status",
                        exception
                );
            }

            Instant paymentCreatedAt;
            try {
                paymentCreatedAt = Instant.parse(
                        requiredText(payload, "createdAt")
                );
            } catch (DateTimeParseException exception) {
                throw new IllegalArgumentException(
                        "Kafka payment event has an invalid createdAt",
                        exception
                );
            }

            boolean firstDelivery =
                    processedEventService.markIfNotProcessed(eventId);

            if (!firstDelivery) {
                log.info(
                        "Skipping duplicate Kafka payment event: {}",
                        eventId
                );
                return;
            }

            historyRepository.save(
                    eventId,
                    paymentId,
                    amount,
                    currency,
                    status,
                    paymentCreatedAt
            );

            log.info(
                    "Recorded payment event {} for payment {} with status {}",
                    eventId,
                    paymentId,
                    status
            );

        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException(
                    "Invalid JSON in Kafka payment event",
                    exception
            );
        }
    }

    private UUID parseUuid(JsonNode payload, String fieldName) {
        try {
            return UUID.fromString(requiredText(payload, fieldName));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Kafka payment event has an invalid " + fieldName,
                    exception
            );
        }
    }

    private String requiredText(JsonNode payload, String fieldName) {
        JsonNode node = payload.get(fieldName);

        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            throw new IllegalArgumentException(
                    "Kafka payment event is missing a valid " + fieldName
            );
        }

        return node.asText();
    }
}
