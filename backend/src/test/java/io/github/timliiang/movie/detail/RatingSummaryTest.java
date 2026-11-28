package io.github.timliiang.movie.detail;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RatingSummaryTest {

    @Test
    void noReviews_hasNoMedian() {
        RatingSummary s = RatingSummary.of(List.of());

        assertThat(s.reviewCount()).isZero();
        assertThat(s.median()).isNull();
        assertThat(s.distribution()).hasSize(10).containsOnly(0);
    }

    @Test
    void oddCount_takesTheMiddleScore() {
        assertThat(RatingSummary.of(List.of(9.1, 2.0, 7.4)).median()).isEqualTo(7.4);
    }

    @Test
    void evenCount_averagesTheTwoMiddleScores() {
        assertThat(RatingSummary.of(List.of(8.0, 7.0, 10.0, 1.0)).median()).isEqualTo(7.5);
    }

    // As doubles, (7.9 + 8.4) / 2 is 8.1499... and would round to 8.1; in tenths it is 81.5 -> 8.2.
    @Test
    void evenCount_roundsTheMeanHalfUpToOneDecimal() {
        assertThat(RatingSummary.of(List.of(7.9, 8.4)).median()).isEqualTo(8.2);
    }

    // The reason for the median: a few 0s do not drag a well-liked film down (the mean here is 6.2).
    @Test
    void outliers_barelyMoveTheMedian() {
        assertThat(RatingSummary.of(List.of(9.0, 9.2, 8.0, 9.0, 8.4, 0.0, 0.0)).median()).isEqualTo(8.4);
    }

    @Test
    void distribution_countsEachScoreRoundedToTheNearestWhole() {
        // 9.6 and 10.0 round to 10, 2.6 to 3, and 0.2 joins the first column.
        RatingSummary s = RatingSummary.of(List.of(10.0, 9.6, 2.6, 0.2));

        assertThat(s.distribution()).containsExactly(1, 0, 1, 0, 0, 0, 0, 0, 0, 2);
        assertThat(s.reviewCount()).isEqualTo(4);
    }

    @Test
    void outOfRangeScores_areIgnored() {
        RatingSummary s = RatingSummary.of(Arrays.asList(-0.1, 10.1, null, Double.NaN, 6.0));

        assertThat(s.reviewCount()).isEqualTo(1);
        assertThat(s.median()).isEqualTo(6.0);
    }
}
