package io.github.timliiang.review.dto;

import io.github.timliiang.review.ReviewTier;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// One row of a member's review list ("Your reviews", profiles): the review's rank and its latest
// watch, plus the film it is about, from the movies table (filled when the film was first
// reviewed), so the page needs no TMDB calls. Built straight from a JPQL constructor query in
// ReviewRepository. Mirrors MyReview in frontend/src/api/reviewApi.ts.
//
// No watchedWith: profiles show this same row to other members, and who someone watched with is
// theirs alone (they see it on the film page, in their watch history).
public record MyReviewResponse(
        Long id,
        Long tmdbId,
        String title,
        // Null when TMDB had no release date.
        Integer releaseYear,
        // Null when TMDB had no poster.
        String posterPath,
        ReviewTier tier,
        double score,
        String reviewText,
        LocalDate watchedDate,
        String platform,
        List<String> tags,
        int watchCount,
        LocalDateTime createdAt
) {}
