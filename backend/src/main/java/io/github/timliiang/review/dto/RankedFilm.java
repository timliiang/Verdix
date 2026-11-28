package io.github.timliiang.review.dto;

// One film in a tier of the signed-in member's ranked list, best first: the opponents for the
// head-to-heads. Just enough to show a poster and a title. Built by a JPQL constructor query.
// Mirrors RankedFilm in frontend/src/api/reviewApi.ts.
public record RankedFilm(
        Long reviewId,
        Long tmdbId,
        String title,
        Integer releaseYear,
        String posterPath,
        double score
) {}
