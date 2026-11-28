package io.github.timliiang.review;

import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The score formula. frontend/src/lib/reviewOptions.ts has a copy (for the "lands at 8.4" preview);
// if a case here changes, that copy must change the same way.
class ReviewTierTest {

    @Test
    void aTiersOnlyFilm_sitsInTheMiddleOfItsSlice() {
        // (67 + 100) / 2 = 83.5 tenths, rounded half up. As doubles this would be 8.3499... -> 8.3.
        assertThat(ReviewTier.LIKED.scoreAt(0, 1)).isEqualTo(8.4);
        assertThat(ReviewTier.FINE.scoreAt(0, 1)).isEqualTo(5.0);
        assertThat(ReviewTier.DISLIKED.scoreAt(0, 1)).isEqualTo(1.7);
    }

    @Test
    void aFullerTier_spansItsWholeSlice() {
        assertThat(ReviewTier.LIKED.scoreAt(0, 2)).isEqualTo(10.0);
        assertThat(ReviewTier.LIKED.scoreAt(1, 2)).isEqualTo(6.7);
        assertThat(ReviewTier.DISLIKED.scoreAt(2, 3)).isEqualTo(0.0);
        // Evenly between: 10.0, 8.9, 7.8, 6.7 (33 tenths in three steps of 11).
        assertThat(IntStream.range(0, 4).mapToDouble(i -> ReviewTier.LIKED.scoreAt(i, 4)).toArray())
                .containsExactly(10.0, 8.9, 7.8, 6.7);
    }

    @Test
    void scores_neverRiseDownTheList_andTiersNeverOverlap() {
        for (ReviewTier tier : ReviewTier.values()) {
            for (int size = 1; size <= 80; size++) {
                double previous = Double.MAX_VALUE;
                for (int i = 0; i < size; i++) {
                    double s = tier.scoreAt(i, size);
                    assertThat(s).isLessThanOrEqualTo(previous);
                    previous = s;
                }
            }
        }
        // The worst possible LIKED score beats the best possible FINE score, and so on down.
        assertThat(ReviewTier.LIKED.scoreAt(1, 2)).isGreaterThan(ReviewTier.FINE.scoreAt(0, 2));
        assertThat(ReviewTier.FINE.scoreAt(1, 2)).isGreaterThan(ReviewTier.DISLIKED.scoreAt(0, 2));
    }

    @Test
    void anIndexOutsideTheTier_isABug() {
        assertThatThrownBy(() -> ReviewTier.FINE.scoreAt(3, 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReviewTier.FINE.scoreAt(0, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
