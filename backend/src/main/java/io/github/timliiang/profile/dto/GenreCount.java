package io.github.timliiang.profile.dto;

// How many of a member's reviewed films are in one genre. Built by a JPQL constructor query in
// ReviewRepository; count(...) is a long in JPQL, hence the type.
public record GenreCount(String genre, long count) {}
