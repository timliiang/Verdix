package io.github.timliiang.ai.dto;

import java.util.List;

// What the client gets back from POST /api/ai/movie-night: the model's choice, with each film's
// title, year, poster and runtime filled in from the catalogue (the model only returns ids, so it
// can't misspell a title or invent a poster).
public record MovieNightResponse(Film pick, List<MovieNightPick.PersonPitch> pitches, List<Film> backups) {

    public record Film(Long tmdbId, String title, Integer releaseYear, String posterPath, Integer runtime, String reason) {}
}
