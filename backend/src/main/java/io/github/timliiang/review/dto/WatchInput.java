package io.github.timliiang.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

// The details of one viewing, as the review form sends them. Shared by all three writes:
//   create   (inside ReviewCreateRequest)  the first logged watch
//   rewatch  (inside RewatchRequest)       a new watch; viewingNumber is ignored, the server counts
//   edit     (PUT body on its own)          changes the latest watch; rank untouched
//
// Every field is optional. Whitelists (platform, tags) and "not in the future" are checked in
// ReviewService, which knows the rules; @Valid covers the shape. Mirrors WatchInput in
// frontend/src/api/reviewApi.ts.
public record WatchInput(
        // How many times the member has now seen the film, this viewing included: 1 for a first
        // watch. Null means 1 on create and "unchanged" on edit.
        @Min(value = 1, message = "Times watched must be at least 1")
        @Max(value = 999, message = "Times watched can be at most 999")
        Integer viewingNumber,

        // Not in the future; checked in ReviewService (see validateWatchedDate).
        LocalDate watchedDate,

        // A WatchOptions.PLATFORMS slug, or null.
        String platform,

        @Size(max = 100, message = "Keep who you watched with under 100 characters")
        String watchedWith,

        // Null is treated as "", a score with no words.
        @Size(max = 1000, message = "Reviews can be at most 1000 characters")
        String reviewText,

        // WatchOptions.TAGS slugs, at most WatchOptions.MAX_TAGS. Null means none.
        @Size(max = 5, message = "Pick at most 5 tags")
        List<String> tags
) {}
