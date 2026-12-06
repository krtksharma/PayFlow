package com.kartik.payflow.health.application;

import org.apache.kafka.clients.admin.AdminClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Properties;
import java.util.concurrent.TimeUnit;

@Service
public class KafkaHealthService {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    public String checkConnection() {
        Properties properties = new Properties();
        properties.put("bootstrap.servers", bootstrapServers);

        try (AdminClient adminClient = AdminClient.create(properties)) {
            adminClient.describeCluster()
                    .clusterId()
                    .get(3, TimeUnit.SECONDS);

            return "UP";
        } catch (Exception exception) {
            return "DOWN";
        }
    }
}