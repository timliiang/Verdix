package io.github.timliiang.review.dto;

import io.github.timliiang.review.ReviewTier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// POST /api/reviews/{id}/rewatch: "I watched it again". Logs a new watch and re-ranks the film,
// since a rewatch is when opinions change.
//
// position counts in the tier's list without this film in it (the frontend leaves it out of the
// head-to-heads: comparing a film with itself would be meaningless). watch.viewingNumber is ignored;
// the server sets it to the previous watch's + 1.
public record RewatchRequest(

        @NotNull(message = "Pick how you felt about it")
        ReviewTier tier,

        @NotNull(message = "Position is required")
        @Min(value = 0, message = "Position can't be negative")
        Integer position,

        @Valid
        @NotNull(message = "Watch details are required")
        WatchInput watch
) {}
