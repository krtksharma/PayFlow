package com.kartik.payflow.messaging.kafka.consumer;

import com.kartik.payflow.messaging.kafka.application.ProcessedKafkaEventService;
import com.kartik.payflow.messaging.kafka.persistence.PaymentEventHistoryRepository;
import com.kartik.payflow.messaging.kafka.persistence.ProcessedKafkaEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
class PaymentEventConsumerTransactionIntegrationTest {

    @Container
    private static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void shouldRollbackProcessedMarkerWhenHistoryInsertFails() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUsername(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.execute("""
                CREATE TABLE payments (id UUID PRIMARY KEY)
                """);
        jdbcTemplate.execute("""
                CREATE TABLE processed_kafka_events (
                    event_id UUID PRIMARY KEY,
                    processed_at TIMESTAMPTZ NOT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE payment_event_history (
                    event_id UUID PRIMARY KEY,
                    payment_id UUID NOT NULL REFERENCES payments(id),
                    amount NUMERIC(19, 2) NOT NULL,
                    currency VARCHAR(3) NOT NULL,
                    status VARCHAR(20) NOT NULL,
                    payment_created_at TIMESTAMPTZ NOT NULL
                )
                """);

        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext()) {
            context.registerBean(DataSource.class, () -> dataSource);
            context.registerBean(JdbcTemplate.class, () -> jdbcTemplate);
            context.register(TransactionTestConfiguration.class);

            context.registerBean(
                    ProcessedKafkaEventRepository.class,
                    () -> new ProcessedKafkaEventRepository(jdbcTemplate)
            );
            context.registerBean(
                    ProcessedKafkaEventService.class,
                    () -> new ProcessedKafkaEventService(
                            context.getBean(ProcessedKafkaEventRepository.class)
                    )
            );
            context.registerBean(
                    PaymentEventHistoryRepository.class,
                    () -> new PaymentEventHistoryRepository(jdbcTemplate)
            );
            context.registerBean(
                    PaymentEventConsumer.class,
                    () -> new PaymentEventConsumer(
                            context.getBean(ProcessedKafkaEventService.class),
                            context.getBean(PaymentEventHistoryRepository.class)
                    )
            );

            context.refresh();

            UUID eventId = UUID.randomUUID();
            UUID nonexistentPaymentId = UUID.randomUUID();

            String payload = """
                    {
                      "eventId": "%s",
                      "paymentId": "%s",
                      "amount": 100.00,
                      "currency": "INR",
                      "status": "COMPLETED",
                      "createdAt": "2026-12-05T00:00:00Z"
                    }
                    """.formatted(eventId, nonexistentPaymentId);

            PaymentEventConsumer consumer =
                    context.getBean(PaymentEventConsumer.class);

            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> consumer.consumePaymentEvent(payload)
            );

            Integer processedCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM processed_kafka_events WHERE event_id = ?",
                    Integer.class,
                    eventId
            );
            Integer historyCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM payment_event_history WHERE event_id = ?",
                    Integer.class,
                    eventId
            );

            assertEquals(0, processedCount);
            assertEquals(0, historyCount);
        }
    }

    @Configuration
    @EnableTransactionManagement
    static class TransactionTestConfiguration {
        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }
    }
}
