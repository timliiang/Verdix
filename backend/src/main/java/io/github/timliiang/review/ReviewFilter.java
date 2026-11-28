package io.github.timliiang.review;

import io.github.timliiang.common.exception.BadRequestException;

// The optional filters on a member's review list (profile pages). Built from raw query params by
// of(), which validates once so the repository only ever sees a sensible combination:
//   genre      exact genre name as stored from TMDB ("Science Fiction"), or null for any
//   min/max    score range, inclusive, defaulting to the full 1-10
//   decade     first year of a decade (1990 = 1990-1999), or null for any year
public record ReviewFilter(String genre, int minRating, int maxRating, Integer decade) {

    public static final int MIN_SCORE = 1;
    public static final int MAX_SCORE = 10;

    public static final ReviewFilter NONE = new ReviewFilter(null, MIN_SCORE, MAX_SCORE, null);

    public static ReviewFilter of(String genre, Integer minRating, Integer maxRating, Integer decade) {
        int min = minRating == null ? MIN_SCORE : minRating;
        int max = maxRating == null ? MAX_SCORE : maxRating;
        if (min < MIN_SCORE || max > MAX_SCORE || min > max)
            throw new BadRequestException("Score range must be within 1-10, with min no greater than max");
        // 1990 is a decade, 1995 is not: rejecting it beats silently rounding to something the
        // client didn't ask for.
        if (decade != null && (decade < 1870 || decade % 10 != 0))
            throw new BadRequestException("decade must be the first year of a decade, like 1990");
        String g = genre == null || genre.isBlank() ? null : genre.strip();
        return new ReviewFilter(g, min, max, decade);
    }

    Integer fromYear() {
        return decade;
    }

    Integer toYear() {
        return decade == null ? null : decade + 10;
    }
}
