package com.kartik.payflow.messaging.kafka.config;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.MessageListener;
import org.springframework.util.backoff.FixedBackOff;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class KafkaRetryDltIntegrationTest {

    private static final String SOURCE = "payment-events";
    private static final String DLT = "payment-events-dlt";

    @Container
    private static final KafkaContainer kafka =
            new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.1"));

    @Test
    void shouldRetryTwiceThenPublishToDlt() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String sourceTopic = SOURCE + "-" + suffix;
        String dltTopic = DLT + "-" + suffix;
        String groupId = "retry-test-" + suffix;

        try (AdminClient admin = AdminClient.create(Map.of(
                "bootstrap.servers", kafka.getBootstrapServers()
        ))) {
            admin.createTopics(List.of(
                    new NewTopic(sourceTopic, 1, (short) 1),
                    new NewTopic(dltTopic, 1, (short) 1)
            )).all().get(20, TimeUnit.SECONDS);
        }

        Map<String, Object> producerProperties = Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class
        );

        DefaultKafkaProducerFactory<String, String> producerFactory =
                new DefaultKafkaProducerFactory<>(producerProperties);

        KafkaTemplate<String, String> template =
                new KafkaTemplate<>(producerFactory);

        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        template,
                        (record, exception) ->
                                new TopicPartition(dltTopic, record.partition())
                );
        recoverer.setFailIfSendResultIsError(true);

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(
                        recoverer,
                        new FixedBackOff(100L, 2L)
                );

        AtomicInteger attempts = new AtomicInteger();
        CountDownLatch dltReceived = new CountDownLatch(1);

        Map<String, Object> consumerProperties = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, groupId,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        );

        KafkaConsumer<String, String> dltConsumer =
                new KafkaConsumer<>(consumerProperties);
        dltConsumer.subscribe(List.of(dltTopic));

        ContainerProperties containerProperties =
                new ContainerProperties(sourceTopic);
        containerProperties.setGroupId(groupId);
        containerProperties.setAckMode(ContainerProperties.AckMode.RECORD);

        ConcurrentMessageListenerContainer<String, String> container =
                new ConcurrentMessageListenerContainer<>(
                        new org.springframework.kafka.core.DefaultKafkaConsumerFactory<>(
                                consumerProperties
                        ),
                        containerProperties
                );

        container.setupMessageListener(
                (MessageListener<String, String>) record -> {
                    attempts.incrementAndGet();
                    throw new IllegalStateException("Simulated transient failure");
                }
        );
        container.setCommonErrorHandler(errorHandler);
        container.start();

        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!container.isRunning() && System.nanoTime() < deadline) {
                Thread.sleep(50);
            }

            try (KafkaProducer<String, String> producer =
                         new KafkaProducer<>(producerProperties)) {
                producer.send(new ProducerRecord<>(
                        sourceTopic, "payment-1", "retry-payload"
                )).get(10, TimeUnit.SECONDS);
            }

            long pollDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            boolean received = false;

            while (!received && System.nanoTime() < pollDeadline) {
                for (ConsumerRecord<String, String> record :
                        dltConsumer.poll(Duration.ofMillis(500))) {
                    assertEquals("retry-payload", record.value());
                    received = true;
                    dltReceived.countDown();
                    break;
                }
            }

            assertTrue(received, "Expected failed message to arrive in the DLT");
            assertTrue(dltReceived.await(1, TimeUnit.SECONDS));
            assertEquals(3, attempts.get(), "Expected initial attempt plus two retries");
        } finally {
            container.stop();
            dltConsumer.close();
            producerFactory.destroy();
        }
    }


}
