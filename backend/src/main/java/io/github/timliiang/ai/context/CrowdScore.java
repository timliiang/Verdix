package io.github.timliiang.ai.context;

// Other members' average score for one film, and how many reviews that average is over.
public record CrowdScore(Long movieId, Double average, Long count) {}
