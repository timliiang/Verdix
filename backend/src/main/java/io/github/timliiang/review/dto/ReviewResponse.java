package io.github.timliiang.review.dto;

import io.github.timliiang.review.Review;
import io.github.timliiang.review.ReviewTier;

import java.time.LocalDateTime;

// A review's rank and score alone, for the plain paged lists (GET /api/reviews/user/{id} and
// /movie/{id}). The member's own full view, with watches and ranks, is ReviewDetailResponse.
public record ReviewResponse(
    Long id,
    Long userId,
    Long movieId,
    ReviewTier tier,
    double score,
    int tierPosition,
    LocalDateTime createdAt
) {
    public static ReviewResponse from(Review review) {
        return new ReviewResponse(
                review.getId(),
                review.getUserId(),
                review.getMovieId(),
                review.getTier(),
                review.getScore(),
                review.getTierPosition(),
                review.getCreatedAt()
        );
    }
}
