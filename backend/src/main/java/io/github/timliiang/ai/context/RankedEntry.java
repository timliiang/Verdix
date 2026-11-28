package io.github.timliiang.ai.context;

import io.github.timliiang.review.ReviewTier;

import java.time.LocalDate;
import java.util.List;

// One film in a member's ranked list, with everything a prompt might mention about it. Most fields
// are optional in the app (no date, no platform, no review), so most may be null or empty;
// PromptContextBuilder leaves out whatever is missing.
//
// rank is the overall position, 1 = favourite: every LIKED film, then FINE, then DISLIKED, each tier
// in its own order. That is the order the member built with head-to-heads.
public record RankedEntry(
        int rank,
        Long reviewId,
        Long movieId,
        Long tmdbId,
        String title,
        Integer releaseYear,
        String posterPath,
        List<String> genres,
        ReviewTier tier,
        double score,
        String reviewText,
        LocalDate watchedDate,
        String platform,
        String watchedWith,
        List<String> tags,
        int viewingNumber
) {
    static RankedEntry of(int rank, RankedEntryRow row, List<String> genres) {
        return new RankedEntry(rank, row.reviewId(), row.movieId(), row.tmdbId(), row.title(), row.releaseYear(),
                row.posterPath(), genres, row.tier(), row.score(), row.reviewText(), row.watchedDate(),
                row.platform(), row.watchedWith(), row.tags() == null ? List.of() : row.tags(), row.viewingNumber());
    }
}
