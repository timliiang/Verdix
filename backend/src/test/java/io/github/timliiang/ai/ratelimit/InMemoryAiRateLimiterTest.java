package io.github.timliiang.ai.ratelimit;

import io.github.timliiang.ai.exception.AiRateLimitedException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryAiRateLimiterTest {

    // A clock the test moves by hand, so a one-hour window takes no real time.
    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-11-28T10:00:00Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final TestClock clock = new TestClock();
    private final InMemoryAiRateLimiter limiter = new InMemoryAiRateLimiter(3, Duration.ofHours(1), clock);

    @Test
    void allowsTheLimit_thenRefusesWithTimeUntilTheOldestCallExpires() {
        limiter.acquire(1L);
        clock.now = clock.now.plus(Duration.ofMinutes(10));
        limiter.acquire(1L);
        limiter.acquire(1L);

        assertThatThrownBy(() -> limiter.acquire(1L))
                .isInstanceOfSatisfying(AiRateLimitedException.class,
                        e -> assertThat(e.getRetryAfter()).isEqualTo(Duration.ofMinutes(50)));
    }

    @Test
    void slotsFreeUpAsCallsLeaveTheWindow() {
        limiter.acquire(1L);
        limiter.acquire(1L);
        limiter.acquire(1L);

        clock.now = clock.now.plus(Duration.ofHours(1));

        assertThatCode(() -> limiter.acquire(1L)).doesNotThrowAnyException();
    }

    @Test
    void eachMemberHasTheirOwnAllowance() {
        limiter.acquire(1L);
        limiter.acquire(1L);
        limiter.acquire(1L);

        assertThatCode(() -> limiter.acquire(2L)).doesNotThrowAnyException();
    }
}
