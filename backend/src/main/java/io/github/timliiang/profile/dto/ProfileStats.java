package io.github.timliiang.profile.dto;

// The numbers at the top of a profile.
//   averageRating  null with no reviews: "no average" is not the same as an average of 0
//   topGenre       the genre with the most reviews (ties broken A-Z), or null with no reviews
public record ProfileStats(long reviewCount, Double averageRating, String topGenre) {}
