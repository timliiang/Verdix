package io.github.timliiang.movie;

import java.util.List;

// A film's catalogue facts straight from TMDB, for the AI features: enough to describe a film to
// the model (genres, a runtime, a synopsis) and to show it back to the member (title, poster).
// A plain record rather than the Movie entity: it is cached in memory (MovieService.getFacts), and
// a cached JPA entity would be a detached object other code might try to save.
public record MovieFacts(
        Long tmdbId,
        String title,
        Integer releaseYear,
        List<String> genres,
        // Minutes; null when TMDB doesn't know it (common for unreleased films).
        Integer runtime,
        String overview,
        String posterPath,
        // ISO 639-1 ("zh"; "cn" is Cantonese). Null when TMDB doesn't say.
        String originalLanguage
) {}
