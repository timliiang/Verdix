package io.github.timliiang.review;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

// A member's verdict on one film: where it sits in their ranked list. What they wrote, when and
// where they watched it, and so on belong to each viewing, in ReviewWatch (one review, many
// watches), so a re-review adds history instead of overwriting it.
//
// The list is stored as (tier, tierPosition): position 0 is the member's favourite film in that
// tier, and positions within a tier are always 0..n-1 with no gaps (ReviewService.renumber keeps
// them that way). score is derived from those two, by ReviewTier.scoreAt. It is stored anyway, as a
// cache, so the database can sort, filter, average and take medians of it without Java.
@Entity
// One review per member per film. The service checks first so the user gets a clear 409; the
// constraint is the guarantee, catching two requests that race past that check (also a 409, via
// GlobalExceptionHandler's DataIntegrityViolationException handler).
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_reviews_user_movie", columnNames = {"userId", "movieId"}),
        indexes = @Index(name = "ix_reviews_user_tier", columnList = "userId, tier, tierPosition"))
@Data
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long movieId;

    // STRING, not the default ORDINAL: ordinals would silently re-map every row if a tier were
    // ever added or reordered.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReviewTier tier;

    @Column(nullable = false)
    private int tierPosition;

    // 0.0-10.0, one decimal. Always ReviewTier.scoreAt(tierPosition, size of the tier).
    @Column(nullable = false)
    private double score;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

}
