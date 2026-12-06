
package com.kartik.payflow.messaging.kafka.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
public class ProcessedKafkaEventRepository {

    private final JdbcTemplate jdbcTemplate;

    public ProcessedKafkaEventRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean markIfNotProcessed(UUID eventId) {

        String sql = """
                INSERT INTO processed_kafka_events (event_id, processed_at)
                VALUES (?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """;

        int rowsInserted = jdbcTemplate.update(
                sql,
                eventId,
                OffsetDateTime.now(ZoneOffset.UTC)
        );

        return rowsInserted == 1;
    }
}
