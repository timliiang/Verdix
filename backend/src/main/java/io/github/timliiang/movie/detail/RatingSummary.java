package io.github.timliiang.movie.detail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

// A film's Verdix rating, from its reviews' 0.0-10.0 scores (each member's score comes from where
// the film sits in their own ranked list; see ReviewTier).
//
// The headline is the median, not the mean: the mean moves with every rating, so a handful of 0s
// ("review bombing") drags an 8.5 film into the 6s; the median moves only when over half the
// ratings do. The distribution is returned too, letting the page show the spread behind the number.
public record RatingSummary(
        int reviewCount,
        // Null when there are no reviews: "no rating yet", not a score of 0. One decimal.
        Double median,
        // distribution.get(i) = how many reviews scored about i + 1 (rounded to the nearest whole
        // number, with 0.0-0.4 counted as 1 so the chart keeps its ten columns); always 10 entries.
        List<Integer> distribution
) {
    public static final double MIN_SCORE = 0.0;
    public static final double MAX_SCORE = 10.0;
    public static final int BUCKETS = 10;

    public static RatingSummary empty() {
        return new RatingSummary(0, null, Collections.nCopies(BUCKETS, 0));
    }

    public static RatingSummary of(List<Double> scores) {
        if (scores == null || scores.isEmpty()) return empty();

        Integer[] counts = new Integer[BUCKETS];
        Arrays.fill(counts, 0);
        // In tenths (8.4 -> 84): scores have one decimal, so as integers the median below is exact.
        List<Long> sorted = new ArrayList<>(scores.size());
        for (Double s : scores) {
            // Scores are always computed in range (ReviewTier.scoreAt), but a stray value must not
            // crash the page or skew the median.
            if (s == null || s.isNaN() || s < MIN_SCORE || s > MAX_SCORE) continue;
            sorted.add(Math.round(s * 10));
            int bucket = (int) Math.max(1, Math.min(BUCKETS, Math.round(s)));
            counts[bucket - 1]++;
        }
        if (sorted.isEmpty()) return empty();
        Collections.sort(sorted);

        // Odd count: the middle value. Even: the mean of the two middle values, rounded half up to
        // one decimal like every score Verdix shows (7.9 and 8.4 -> 81.5 tenths -> 8.2). Tenths,
        // not doubles, because (7.9 + 8.4) / 2 as doubles is 8.149999..., which rounds to 8.1.
        int n = sorted.size();
        long medianTenths = n % 2 == 1
                ? sorted.get(n / 2)
                : Math.round((sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0);

        return new RatingSummary(n, medianTenths / 10.0, List.of(counts));
    }
}
