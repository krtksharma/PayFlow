package com.kartik.payflow.messaging.kafka.producer;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

@Service
public class PaymentEventProducer {

    private static final String PAYMENT_TOPIC = "payment-events";

    private final KafkaTemplate<String, String> kafkaTemplate;

    public PaymentEventProducer(
            KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public CompletableFuture<SendResult<String, String>> publish(
            String key,
            String payload,
            String eventId) {

        ProducerRecord<String, String> record =
                new ProducerRecord<>(PAYMENT_TOPIC, key, payload);

        record.headers().add(
                "event-id",
                eventId.getBytes(StandardCharsets.UTF_8)
        );

        return kafkaTemplate.send(record);
    }
}