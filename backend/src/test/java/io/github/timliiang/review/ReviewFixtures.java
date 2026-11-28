package io.github.timliiang.review;

import java.time.LocalDate;
import java.util.List;

// Test data straight into the repositories, bypassing ReviewService: a review at a given rank, with
// its first watch. Integration tests use it to set up a known list before calling the API. The
// score is passed in, not computed, so a test states exactly the numbers it then asserts on.
public final class ReviewFixtures {

    private ReviewFixtures() {}

    public static Review save(ReviewRepository reviews, ReviewWatchRepository watches,
                              Long userId, Long movieId, ReviewTier tier, int position, double score,
                              String text, LocalDate watchedDate, String... tags) {
        Review r = new Review();
        r.setUserId(userId);
        r.setMovieId(movieId);
        r.setTier(tier);
        r.setTierPosition(position);
        r.setScore(score);
        r = reviews.save(r);

        ReviewWatch w = new ReviewWatch();
        w.setReviewId(r.getId());
        w.setViewingNumber(1);
        w.setReviewText(text);
        w.setWatchedDate(watchedDate);
        w.setTags(new java.util.ArrayList<>(List.of(tags)));
        watches.save(w);
        return r;
    }

    // Watches first, mirroring the real deletes (they hang off the review rows).
    public static void clear(ReviewWatchRepository watches, ReviewRepository reviews) {
        watches.deleteAll();
        reviews.deleteAll();
    }
}
