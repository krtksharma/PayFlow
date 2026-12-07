package com.kartik.payflow.health.application;

import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Service;

@Service
public class RedisHealthService {

    private final RedisConnectionFactory redisConnectionFactory;

    public RedisHealthService(RedisConnectionFactory redisConnectionFactory) {
        this.redisConnectionFactory = redisConnectionFactory;
    }

    public String checkConnection() {
        try (RedisConnection connection = redisConnectionFactory.getConnection()) {
            String response = connection.ping();
            return response != null ? response : "DOWN";
        } catch (Exception exception) {
            return "DOWN";
        }
    }
}