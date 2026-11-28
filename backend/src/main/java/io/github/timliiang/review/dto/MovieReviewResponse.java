package io.github.timliiang.review.dto;

import io.github.timliiang.review.ReviewTier;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// A review as the public film page shows it: the author's username instead of their user id, the
// latest watch's details, and nothing private (no email, no watchedWith). Built straight from a JPQL
// constructor query in ReviewRepository. Mirrors MovieReview in frontend/src/lib/movieTypes.ts.
//
// username, displayName and userImageUrl are all null when the author chose "Hide from film pages"
// (Settings > Privacy): the page shows "A Verdix member". The author still sees their own name.
public record MovieReviewResponse(
        Long id,
        String username,
        String displayName,
        String userImageUrl,
        ReviewTier tier,
        double score,
        String reviewText,
        LocalDate watchedDate,
        String platform,
        List<String> tags,
        int watchCount,
        LocalDateTime createdAt
) {}
