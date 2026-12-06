
package com.kartik.payflow.messaging.kafka.application;

import com.kartik.payflow.messaging.kafka.persistence.ProcessedKafkaEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProcessedKafkaEventService {

    private final ProcessedKafkaEventRepository repository;

    public ProcessedKafkaEventService(
            ProcessedKafkaEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public boolean markIfNotProcessed(UUID eventId) {
        return repository.markIfNotProcessed(eventId);
    }
}
