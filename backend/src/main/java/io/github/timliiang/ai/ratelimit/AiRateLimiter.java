package io.github.timliiang.ai.ratelimit;

// A per-member allowance of AI calls. An interface so the in-memory version can be swapped for a
// shared one (Redis, or Bucket4j over Postgres) once more than one backend instance runs: an
// in-memory limit is per instance, so two instances would each allow the full amount.
public interface AiRateLimiter {

    // Takes one call from the member's allowance, or throws AiRateLimitedException if none is left.
    void acquire(Long userId);
}
