package io.github.timliiang.review.dto;

import io.github.timliiang.review.ReviewTier;

import java.time.LocalDateTime;
import java.util.List;

// The signed-in member's own review of a film, in full: where it ranks and every watch they logged.
// Returned by GET /api/reviews/mine and by every review write, so after saving, the page has the new
// rank without a second request. Mirrors SavedReview in frontend/src/api/reviewApi.ts.
public record ReviewDetailResponse(
        Long id,
        Long movieId,
        ReviewTier tier,
        double score,
        // 1-based: 1 is their favourite film in this tier.
        int tierRank,
        int tierSize,
        // 1-based across all their films: LIKED films first, then FINE, then DISLIKED.
        int overallRank,
        int rankedCount,
        // The latest watch's viewingNumber: how many times they've seen it.
        int watchCount,
        // Newest first, so watches.get(0) is the current one (the one Edit changes).
        List<WatchResponse> watches,
        LocalDateTime createdAt
) {}
