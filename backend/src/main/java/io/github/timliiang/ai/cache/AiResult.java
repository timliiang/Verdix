package io.github.timliiang.ai.cache;

import io.github.timliiang.ai.AiFeature;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

// One saved AI answer: the newest result of a feature for one member and one key (a period like
// "2026-10", a film's tmdb id, or "all" for features with one result per member).
//
// contextHash is a SHA-256 of everything that produced the answer: the vendor and model, the system
// prompt, and the exact context text. A later request rebuilds the context and compares hashes:
// equal means nothing that matters changed, so the saved answer is still right; different (a film
// re-ranked, a new review, an edited prompt, another model) means generate again. That one
// comparison replaces every "invalidate when X changes" rule a feature would otherwise need.
//
// The unique key holds only the newest result per (member, feature, key): a new answer overwrites
// the old row, so the table can't grow without bound.
@Entity
@Table(name = "ai_results", uniqueConstraints = @UniqueConstraint(
        name = "uk_ai_results_user_feature_key", columnNames = {"user_id", "feature", "cache_key"}))
@Data
public class AiResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AiFeature feature;

    @Column(name = "cache_key", nullable = false, length = 64)
    private String cacheKey;

    // Hex SHA-256: always 64 characters.
    @Column(name = "context_hash", nullable = false, length = 64)
    private String contextHash;

    // The validated answer, as JSON. Only ever written after grounding checks passed.
    @Column(name = "result_json", nullable = false, columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
