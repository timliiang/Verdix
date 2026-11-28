package io.github.timliiang.ai.context;

// One (film, genre) pair from the movie_genres table.
public record GenreRow(Long movieId, String genre) {}
