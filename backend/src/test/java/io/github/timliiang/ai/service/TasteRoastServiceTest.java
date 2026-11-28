package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.AiTestSupport;
import io.github.timliiang.ai.AiTestSupport.FakeChat;
import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.context.CrowdScore;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.dto.TasteRoast;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.security.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TasteRoastServiceTest {

    private final FakeChat chat = new FakeChat();
    private final AuthService auth = mock(AuthService.class);
    private final TasteDataLoader loader = mock(TasteDataLoader.class);
    private final AiResultCache cache = mock(AiResultCache.class);
    private final TasteRoastService service = new TasteRoastService(auth, loader, new PromptContextBuilder(),
            chat.gateway(cache, mock(AiRateLimiter.class)));

    private static TasteRoast roast(int slides) {
        return new TasteRoast(IntStream.range(0, slides)
                .mapToObj(i -> new TasteRoast.Slide("Headline " + i, "Body " + i, "films logged: 8")).toList(),
                "The Slow-Burn Loyalist", "Eight films, zero rush.");
    }

    @BeforeEach
    void setUp() {
        when(auth.getCurrentUserId()).thenReturn(7L);
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 8, LocalDate.of(2026, 10, 15)));
        when(loader.crowdScores(any(), eq(7L))).thenReturn(Map.of());
        when(cache.find(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void periods_parseToHalfOpenRanges() {
        RoastPeriod month = RoastPeriod.parse("2026-10");
        assertThat(month.label()).isEqualTo("October 2026");
        assertThat(month.contains(LocalDate.of(2026, 10, 31))).isTrue();
        assertThat(month.contains(LocalDate.of(2026, 11, 1))).isFalse();
        assertThat(RoastPeriod.parse("2026").contains(LocalDate.of(2026, 12, 31))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "26", "2026-1", "2026-13", "2026-10-01", "October"})
    void badPeriods_areBadRequests(String period) {
        assertThatThrownBy(() -> service.roast(period)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void tooFewFilmsInThePeriod_isNotEnoughData_andNeverCallsTheModel() {
        // All 8 films were watched in October; November has none.
        assertThatThrownBy(() -> service.roast("2026-11"))
                .isInstanceOf(NotEnoughDataException.class)
                .hasMessageContaining("November 2026").hasMessageContaining("0 so far");
        assertThat(chat.calls()).isZero();
    }

    @Test
    void statsAreComputedInJava_andSentAsFinishedFacts() {
        UserTaste taste = AiTestSupport.taste(7L, 8, LocalDate.of(2026, 10, 15));
        // Film 2 (movie id 502, scored 9.7): others average 5.0 over 3 reviews, the biggest gap.
        Map<String, Object> stats = service.stats(RoastPeriod.parse("2026-10"), taste,
                Map.of(502L, new CrowdScore(502L, 5.0, 3L), 503L, new CrowdScore(503L, 9.0, 1L)));

        assertThat(stats).containsEntry("films logged", 8L)
                .containsEntry("top genre", "Drama: 8 of 8 (100%) of films")
                .containsEntry("top companion", "Sam: 2 of 8 (25%) of viewings")
                .containsEntry("viewings in a theater", "4 of 8 (50%)")
                .containsEntry("rewatches", 0L)
                .containsEntry("top tags", "slow burn ×2")
                .containsEntry("films per tier", "liked it 4, it was fine 4")
                .containsEntry("biggest gap vs other members", "Film 2: you 9.7, other members average 5.0 over 3 reviews (+4.7)");
    }

    @Test
    void sendsTopAndBottomSlices_andCachesByPeriod() {
        // 14 films: the top 10 and a bottom 5 that stops short of overlapping it (#11-14).
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 14, LocalDate.of(2026, 10, 15)));
        chat.answers(TasteRoast.class, roast(6));

        TasteRoast result = service.roast("2026-10");

        assertThat(result.slides()).hasSize(6);
        String context = chat.userMessages().getFirst();
        assertThat(context).contains("<stats>").contains("<top_films>\n#1 | tmdb:1001")
                .contains("<bottom_films>\n#11 | tmdb:1011").contains("#14 | tmdb:1014");
        verify(cache).save(eq(7L), eq(AiFeature.TASTE_ROAST), eq("2026-10"), anyString(), eq(result));
    }

    @Test
    void cachedWrapped_isReturnedWithoutCallingTheModel() {
        TasteRoast saved = roast(5);
        when(cache.find(eq(7L), eq(AiFeature.TASTE_ROAST), eq("2026-10"), anyString(), eq(TasteRoast.class)))
                .thenReturn(Optional.of(saved));

        assertThat(service.roast("2026-10")).isSameAs(saved);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void wrongSlideCount_isRetriedOnce() {
        chat.answers(TasteRoast.class, roast(3), roast(5));

        assertThat(service.roast("2026-10").slides()).hasSize(5);
        assertThat(chat.userMessages().get(1)).contains("slides had 3 items; it needs 5 to 7");
    }

    @Test
    void slideWithoutAStat_isRejected() {
        TasteRoast unanchored = new TasteRoast(List.of(
                new TasteRoast.Slide("a", "b", "x"), new TasteRoast.Slide("a", "b", "x"), new TasteRoast.Slide("a", "b", "x"),
                new TasteRoast.Slide("a", "b", "x"), new TasteRoast.Slide("a", "b", "")), "P", "R");
        chat.answers(TasteRoast.class, unanchored, roast(5));

        service.roast("2026-10");

        assertThat(chat.userMessages().get(1)).contains("referencedStat was empty");
    }
}
