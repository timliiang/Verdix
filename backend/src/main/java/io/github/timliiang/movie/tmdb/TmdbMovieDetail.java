package io.github.timliiang.movie.tmdb;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record TmdbMovieDetail(
    Long id,
    String title,
    @JsonProperty("release_date") String releaseDate,
    @JsonProperty("poster_path") String posterPath,
    String overview,
    List<TmdbGenre> genres,
    // Minutes. TMDB sends 0 or null when unknown; MovieService treats both as unknown.
    Integer runtime,
    // ISO 639-1, as in TmdbListMovie.
    @JsonProperty("original_language") String originalLanguage
) {}
