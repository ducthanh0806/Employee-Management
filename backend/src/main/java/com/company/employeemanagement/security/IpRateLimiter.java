package com.company.employeemanagement.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class IpRateLimiter {

    private static final int MAX_REQUESTS = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_TRACKED_IPS = 10_000;

    private final ConcurrentHashMap<String, Deque<Instant>> buckets = new ConcurrentHashMap<>();
    private final Clock clock;

    public IpRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean tryAcquire(String ip) {
        String key = StringUtils.hasText(ip) ? ip.trim() : "unknown";
        Instant now = clock.instant();
        Instant cutoff = now.minus(WINDOW);

        if (buckets.size() >= MAX_TRACKED_IPS && !buckets.containsKey(key)) {
            purgeStaleBuckets(cutoff);
            if (buckets.size() >= MAX_TRACKED_IPS) {
                return false;
            }
        }

        AtomicBoolean allowed = new AtomicBoolean(false);
        buckets.compute(key, (k, existing) -> {
            Deque<Instant> deque = existing != null ? existing : new ArrayDeque<>();
            while (!deque.isEmpty() && !deque.peekFirst().isAfter(cutoff)) {
                deque.pollFirst();
            }
            if (deque.size() < MAX_REQUESTS) {
                deque.addLast(now);
                allowed.set(true);
            }
            return deque.isEmpty() ? null : deque;
        });

        return allowed.get();
    }

    private void purgeStaleBuckets(Instant cutoff) {
        buckets.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && !deque.peekFirst().isAfter(cutoff)) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
