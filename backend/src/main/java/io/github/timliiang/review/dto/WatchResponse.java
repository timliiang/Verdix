package io.github.timliiang.review.dto;

import io.github.timliiang.review.ReviewWatch;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// One logged viewing, as its author sees it (watchedWith included: it is only ever sent to them).
public record WatchResponse(
        Long id,
        int viewingNumber,
        LocalDate watchedDate,
        String platform,
        String watchedWith,
        String reviewText,
        List<String> tags,
        LocalDateTime createdAt
) {
    public static WatchResponse from(ReviewWatch w) {
        return new WatchResponse(w.getId(), w.getViewingNumber(), w.getWatchedDate(), w.getPlatform(),
                w.getWatchedWith(), w.getReviewText(), List.copyOf(w.getTags()), w.getCreatedAt());
    }
}
