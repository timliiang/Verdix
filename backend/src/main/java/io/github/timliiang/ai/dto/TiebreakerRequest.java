package io.github.timliiang.ai.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// POST /api/ai/tiebreaker. The two films in the head-to-head, by TMDB id: the same id every other
// film endpoint uses (/api/movies/{tmdbId}, RankedFilm.tmdbId), so the frontend passes what it has.
public record TiebreakerRequest(
        @NotNull @Positive Long movieAId,
        @NotNull @Positive Long movieBId
) {}
