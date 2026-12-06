
package com.kartik.payflow.ratelimit;

import com.kartik.payflow.ratelimit.RedisRateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RedisRateLimitService rateLimitService;
    private final boolean rateLimitEnabled;
    private final long maxRequests;

    public RateLimitInterceptor(
            RedisRateLimitService rateLimitService,
            @Value("${payflow.rate-limit.enabled:true}")
            boolean rateLimitEnabled,
            @Value("${payflow.rate-limit.max-requests:60}")
            long maxRequests
    ) {
        this.rateLimitService = rateLimitService;
        this.rateLimitEnabled = rateLimitEnabled;
        this.maxRequests = maxRequests;
    }

    @Override
    public boolean preHandle(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler
    ) throws IOException {

        if (!rateLimitEnabled) {
            return true;
        }

        String clientIp = request.getRemoteAddr();

        RedisRateLimitService.RateLimitResult result =
                rateLimitService.checkLimit(clientIp);

        response.setHeader(
                "X-RateLimit-Limit",
                String.valueOf(maxRequests)
        );

        response.setHeader(
                "X-RateLimit-Remaining",
                String.valueOf(
                        Math.max(0, maxRequests - result.requestCount())
                )
        );

        if (!result.allowed()) {
            response.setStatus(429);
            response.setHeader(
                    "Retry-After",
                    String.valueOf(result.retryAfterSeconds())
            );

            response.setContentType("application/json");
            response.getWriter().write(
                    """
                    {
                        "status": 429,
                        "error": "Too Many Requests",
                        "message": "API request limit exceeded. Please try again later."
                    }
                    """
            );

            return false;
        }

        return true;
    }
}
