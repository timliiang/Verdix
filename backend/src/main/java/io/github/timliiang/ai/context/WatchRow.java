package io.github.timliiang.ai.context;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// One logged viewing (a ReviewWatch row) with the film it belongs to.
public record WatchRow(
        Long reviewId,
        Long movieId,
        int viewingNumber,
        LocalDate watchedDate,
        LocalDateTime loggedAt,
        String platform,
        String watchedWith,
        List<String> tags
) {
    // When it happened, for "this month" questions: the date the member gave, or else the day they
    // logged it (watch dates are optional, and most people log the same day they watch).
    public LocalDate effectiveDate() {
        return watchedDate != null ? watchedDate : loggedAt.toLocalDate();
    }

    public boolean isRewatch() {
        return viewingNumber > 1;
    }

    public boolean hasCompany() {
        return watchedWith != null && !watchedWith.isBlank();
    }
}
