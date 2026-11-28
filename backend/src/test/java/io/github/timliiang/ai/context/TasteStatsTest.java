package io.github.timliiang.ai.context;

import io.github.timliiang.ai.AiTestSupport;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TasteStatsTest {

    private static WatchRow watch(String with, String platform, int viewing) {
        return new WatchRow(1L, 1L, viewing, null, LocalDateTime.of(2026, 10, 1, 12, 0), platform, with, List.of());
    }

    @Test
    void percent_roundsHalfUp_andSurvivesZero() {
        assertThat(TasteStats.percent(2, 3)).isEqualTo(67);
        assertThat(TasteStats.percent(1, 8)).isEqualTo(13);   // 12.5 rounds up
        assertThat(TasteStats.percent(0, 0)).isZero();
        assertThat(TasteStats.share(3, 12)).isEqualTo("3 of 12 (25%)");
    }

    @Test
    void topCompanion_mergesSpellingsOfOnePerson() {
        List<WatchRow> watches = List.of(watch("Sam", null, 1), watch(" sam ", null, 1), watch("SAM", null, 1),
                watch("Priya", null, 1), watch(null, null, 1), watch("  ", null, 1));

        assertThat(TasteStats.topCompanion(watches)).contains(new TasteStats.Count("Sam", 3));
        assertThat(TasteStats.topCompanion(List.of(watch(null, null, 1)))).isEmpty();
    }

    @Test
    void counts_areMostFirst_thenAlphabetical() {
        UserTaste taste = AiTestSupport.taste(1L, 6, LocalDate.of(2026, 10, 1));

        // Every film is Drama; odd-numbered ones are Comedy too.
        assertThat(TasteStats.genres(taste.entries()))
                .containsExactly(new TasteStats.Count("Drama", 6), new TasteStats.Count("Comedy", 3));
        assertThat(TasteStats.list(TasteStats.platforms(taste.watches()), 2))
                .isEqualTo("in a theater ×3, on netflix ×3");
        assertThat(TasteStats.list(TasteStats.watchTags(taste.watches()), 5)).isEqualTo("slow burn ×2");
    }

    @Test
    void rewatchesAndCompany_areCountedFromWatches() {
        List<WatchRow> watches = List.of(watch("Sam", "theater", 1), watch(null, "theater", 2), watch(null, "netflix", 3));

        assertThat(TasteStats.count(watches, WatchRow::isRewatch)).isEqualTo(2);
        assertThat(TasteStats.count(watches, WatchRow::hasCompany)).isEqualTo(1);
    }
}
