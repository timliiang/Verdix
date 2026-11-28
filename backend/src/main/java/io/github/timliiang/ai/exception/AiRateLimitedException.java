package io.github.timliiang.ai.exception;

import java.time.Duration;

// 429 Too Many Requests, with how long until the next AI request will be allowed (sent as the
// Retry-After header, in seconds).
public class AiRateLimitedException extends RuntimeException {

    private final Duration retryAfter;

    public AiRateLimitedException(Duration retryAfter) {
        super("You've used the AI features a lot in a short time. Try again in a few minutes.");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
