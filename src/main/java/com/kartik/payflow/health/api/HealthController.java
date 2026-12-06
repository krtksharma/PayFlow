package com.kartik.payflow.health.api;

import com.kartik.payflow.health.application.KafkaHealthService;
import com.kartik.payflow.health.application.RedisHealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final RedisHealthService redisHealthService;
    private final KafkaHealthService kafkaHealthService;

    public HealthController(
            RedisHealthService redisHealthService,
            KafkaHealthService kafkaHealthService) {
        this.redisHealthService = redisHealthService;
        this.kafkaHealthService = kafkaHealthService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        String redisStatus = redisHealthService.checkConnection();
        String kafkaStatus = kafkaHealthService.checkConnection();

        String overallStatus =
                "PONG".equals(redisStatus) && "UP".equals(kafkaStatus)
                        ? "UP" : "DEGRADED";

        return Map.of(
                "status", overallStatus,
                "redis", redisStatus,
                "kafka", kafkaStatus
        );
    }
}