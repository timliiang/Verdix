package io.github.timliiang.review.dto;

import io.github.timliiang.review.ReviewTier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// POST /api/reviews: a first review, already ranked.
//
// The head-to-heads happen in the browser (they are just the member answering questions), so what
// arrives here is their result: the tier and the index within it where the film belongs, counting
// in the tier's list as GET /api/users/me/rankings returned it (0 = above everything). A position
// past the end, say because a film was deleted in another tab meanwhile, is clamped to the bottom.
public record ReviewCreateRequest(

        @NotNull(message = "TmdbId is required")
        Long tmdbId,

        @NotNull(message = "Pick how you felt about it")
        ReviewTier tier,

        @NotNull(message = "Position is required")
        @Min(value = 0, message = "Position can't be negative")
        Integer position,

        @Valid
        @NotNull(message = "Watch details are required")
        WatchInput watch
) {}
