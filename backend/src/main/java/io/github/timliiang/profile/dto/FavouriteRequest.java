package io.github.timliiang.profile.dto;

import jakarta.validation.constraints.NotNull;

// PUT /api/users/me/favourite. The film by its TMDB id, like every other film reference the
// frontend sends.
public record FavouriteRequest(@NotNull(message = "tmdbId is required") Long tmdbId) {}
