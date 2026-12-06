
package com.kartik.payflow.health.application;

import org.apache.kafka.clients.admin.AdminClient;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class KafkaHealthService {

    private final KafkaProperties kafkaProperties;

    public KafkaHealthService(KafkaProperties kafkaProperties) {
        this.kafkaProperties = kafkaProperties;
    }

    public String checkConnection() {
        try (AdminClient adminClient =
                     AdminClient.create(kafkaProperties.buildAdminProperties())) {

            adminClient.describeCluster()
                    .clusterId()
                    .get(3, TimeUnit.SECONDS);

            return "UP";
        } catch (Exception exception) {
            return "DOWN";
        }
    }
}
