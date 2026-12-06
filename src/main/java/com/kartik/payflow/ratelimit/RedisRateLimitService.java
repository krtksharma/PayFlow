
package com.kartik.payflow.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class RedisRateLimitService {

    private final StringRedisTemplate redisTemplate;
    private final long maxRequests;
    private final long windowSeconds;
    private final DefaultRedisScript<Long> rateLimitScript;

    public RedisRateLimitService(
            StringRedisTemplate redisTemplate,
            @Value("${payflow.rate-limit.max-requests}") long maxRequests,
            @Value("${payflow.rate-limit.window-seconds}") long windowSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.maxRequests = maxRequests;
        this.windowSeconds = windowSeconds;

        this.rateLimitScript = new DefaultRedisScript<>();
        this.rateLimitScript.setScriptText("""
                local current = redis.call('INCR', KEYS[1])

                if current == 1 then
                    redis.call('EXPIRE', KEYS[1], ARGV[1])
                end

                return current
                """);
        this.rateLimitScript.setResultType(Long.class);
    }

    public RateLimitResult checkLimit(String clientIp) {

        String key = "payflow:rate-limit:" + clientIp;

        Long requestCount = redisTemplate.execute(
                rateLimitScript,
                List.of(key),
                String.valueOf(windowSeconds)
        );

        if (requestCount == null) {
            throw new IllegalStateException(
                    "Redis did not return a rate-limit count"
            );
        }

        boolean allowed = requestCount <= maxRequests;

        Long remainingSeconds =
                redisTemplate.getExpire(key, TimeUnit.SECONDS);

        long retryAfterSeconds =
                remainingSeconds == null || remainingSeconds < 1
                        ? 1
                        : remainingSeconds;

        return new RateLimitResult(
                allowed,
                requestCount,
                retryAfterSeconds
        );
    }

    public record RateLimitResult(
            boolean allowed,
            long requestCount,
            long retryAfterSeconds
    ) {
    }
}
