package com.vitalink.copilot;

import com.vitalink.shared.DomainException;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-user token bucket for LLM calls: protects model capacity (GPU minutes cost money) and
 * stops one runaway client from starving the care team. 20 requests burst, refill 1 every 3 s.
 * Single-node; swap for a Redis-backed bucket (Bucket4j) when running many replicas.
 */
@Component
public class RateLimiter {
    private static final int CAPACITY = 20;
    private static final double REFILL_PER_SECOND = 1.0 / 3.0;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public void acquire(String key) {
        if (!buckets.computeIfAbsent(key, k -> new Bucket()).tryConsume())
            throw new RateLimitExceededException("Copilot rate limit reached — please wait a few seconds");
    }

    public static class RateLimitExceededException extends DomainException {
        public RateLimitExceededException(String message) { super(message); }
    }

    private static final class Bucket {
        private double tokens = CAPACITY;
        private long lastRefillNanos = System.nanoTime();

        synchronized boolean tryConsume() {
            long now = System.nanoTime();
            tokens = Math.min(CAPACITY, tokens + (now - lastRefillNanos) / 1e9 * REFILL_PER_SECOND);
            lastRefillNanos = now;
            if (tokens < 1) return false;
            tokens -= 1;
            return true;
        }
    }
}
