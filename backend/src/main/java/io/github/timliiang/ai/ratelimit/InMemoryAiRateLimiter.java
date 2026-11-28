package io.github.timliiang.ai.ratelimit;

import io.github.timliiang.ai.exception.AiRateLimitedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// A sliding window: at most maxRequests model calls in any `window`-long stretch, per member.
//
// Each member has a queue of the times of their recent calls. A new call first drops the times
// older than the window, then is allowed if fewer than maxRequests remain. Unlike a fixed window
// ("20 per clock hour"), there is no boundary to burst across: 20 calls at 10:59 and 20 more at
// 11:00 is impossible here.
//
// Only real model calls are counted: AiGateway asks for a slot after the cache misses, so
// reopening a saved Wrapped is free.
@Component
public class InMemoryAiRateLimiter implements AiRateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<Long, Deque<Instant>> calls = new ConcurrentHashMap<>();

    @Autowired
    public InMemoryAiRateLimiter(@Value("${app.ai.rate-limit.max-requests:20}") int maxRequests,
                                 @Value("${app.ai.rate-limit.window:1h}") Duration window) {
        this(maxRequests, window, Clock.systemUTC());
    }

    // The clock is a parameter so tests can move time forward instead of sleeping.
    InMemoryAiRateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }

    @Override
    public void acquire(Long userId) {
        Deque<Instant> times = calls.computeIfAbsent(userId, id -> new ArrayDeque<>());
        // One member's two simultaneous requests must not both take the last slot, so check-and-add
        // happens under that member's lock. Other members are never blocked.
        synchronized (times) {
            Instant now = clock.instant();
            Instant cutoff = now.minus(window);
            while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) times.pollFirst();
            if (times.size() >= maxRequests) {
                // The oldest call leaves the window first; that's when a slot frees up.
                throw new AiRateLimitedException(Duration.between(now, times.peekFirst().plus(window)));
            }
            times.addLast(now);
        }
    }
}
