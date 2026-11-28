package io.github.timliiang.review;

import io.github.timliiang.common.exception.BadRequestException;

import java.util.Arrays;
import java.util.Locale;

// The optional filters on a member's review list (profile pages). Built from raw query params by
// of(), which validates once so the repository only ever sees a sensible combination:
//   genre      exact genre name as stored from TMDB ("Science Fiction"), or null for any
//   tier       liked / fine / disliked, or null for any
//   decade     first year of a decade (1990 = 1990-1999), or null for any year
//
// Tier rather than a score range: scores are now one-decimal and derived from rank, so bands of
// whole numbers would leave gaps (an 8.5 is in neither 7-8 nor 9-10), and "what did they love?"
// is exactly what a tier already answers.
public record ReviewFilter(String genre, ReviewTier tier, Integer decade) {

    public static final ReviewFilter NONE = new ReviewFilter(null, null, null);

    public static ReviewFilter of(String genre, String tier, Integer decade) {
        // 1990 is a decade, 1995 is not: rejecting it beats silently rounding to something the
        // client didn't ask for.
        if (decade != null && (decade < 1870 || decade % 10 != 0))
            throw new BadRequestException("decade must be the first year of a decade, like 1990");
        String g = genre == null || genre.isBlank() ? null : genre.strip();
        return new ReviewFilter(g, parseTier(tier), decade);
    }

    private static ReviewTier parseTier(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return ReviewTier.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("tier must be one of: " + Arrays.toString(ReviewTier.values()));
        }
    }

    Integer fromYear() {
        return decade;
    }

    Integer toYear() {
        return decade == null ? null : decade + 10;
    }
}
