package io.github.timliiang.ai.context;

import io.github.timliiang.review.ReviewTier;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// One ranked film as the database returns it (AiDataRepository.findEntries), before genres and the
// overall rank are attached. TasteDataLoader turns these into RankedEntry.
public record RankedEntryRow(
        Long reviewId,
        Long movieId,
        Long tmdbId,
        String title,
        Integer releaseYear,
        String posterPath,
        ReviewTier tier,
        int tierPosition,
        double score,
        String reviewText,
        LocalDate watchedDate,
        String platform,
        String watchedWith,
        List<String> tags,
        int viewingNumber,
        LocalDateTime reviewedAt
) {}
