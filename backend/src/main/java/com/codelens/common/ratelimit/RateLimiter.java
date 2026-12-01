package com.codelens.common.ratelimit;

import com.codelens.common.error.RateLimitExceededException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * In-memory sliding-window rate limiter keyed by an arbitrary string (user id,
 * IP address). It is per-instance; a multi-instance deployment would back the
 * same interface with a shared store such as Redis.
 */
@Component
public class RateLimiter {

    private final Map<String, Deque<Instant>> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Records one request for {@code key}, or throws when the key already made
     * {@code maxRequests} requests within {@code window}.
     */
    public void acquire(String key, int maxRequests, Duration window, String message) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(window);
        Deque<Instant> hits = windows.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (hits) {
            while (!hits.isEmpty() && !hits.peekFirst().isAfter(cutoff)) {
                hits.pollFirst();
            }
            if (hits.size() >= maxRequests) {
                Duration retryAfter = Duration.between(now, hits.peekFirst().plus(window));
                throw new RateLimitExceededException(message, retryAfter);
            }
            hits.addLast(now);
        }
    }

    /** Clears the history for a key, for example after a successful login. */
    public void reset(String key) {
        windows.remove(key);
    }

    /** Drops keys that have been idle for a day so the map cannot grow forever. */
    @Scheduled(fixedDelay = 600_000)
    void evictIdleKeys() {
        Instant cutoff = clock.instant().minus(Duration.ofHours(24));
        windows.entrySet().removeIf(entry -> {
            Deque<Instant> hits = entry.getValue();
            synchronized (hits) {
                return hits.isEmpty() || !hits.peekLast().isAfter(cutoff);
            }
        });
    }
}
