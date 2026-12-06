package com.kartik.payflow.messaging.kafka.persistence;

import com.kartik.payflow.payment.domain.PaymentStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Repository
public class PaymentEventHistoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public PaymentEventHistoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(
            UUID eventId,
            UUID paymentId,
            BigDecimal amount,
            String currency,
            PaymentStatus status,
            Instant paymentCreatedAt
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO payment_event_history (
                    event_id,
                    payment_id,
                    amount,
                    currency,
                    status,
                    payment_created_at
                )
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                eventId,
                paymentId,
                amount,
                currency,
                status.name(),
                Timestamp.from(paymentCreatedAt)
        );
    }
}
