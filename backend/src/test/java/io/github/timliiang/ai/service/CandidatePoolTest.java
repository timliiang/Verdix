package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiTestSupport;
import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.movie.tmdb.TmdbListMovie;
import io.github.timliiang.review.ReviewTier;
import org.junit.jupiter.api.Test;
import org.springframework.util.MultiValueMap;

import java.time.LocalDate;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class CandidatePoolTest {

    private final MovieService movies = mock(MovieService.class);
    private final CandidatePool pool = new CandidatePool(movies);

    private static TmdbListMovie listed(long id, String date, double popularity) {
        return new TmdbListMovie(id, "Film " + id, date, "/" + id + ".jpg", List.of(), popularity, "en");
    }

    private static MovieFacts facts(long id, Integer runtime) {
        return new MovieFacts(id, "Film " + id, 2010, List.of("Drama"), runtime, "Plot", "/" + id + ".jpg", "en");
    }

    @Test
    void filmsRelatedToSeveralSeeds_rankFirst_andLoggedOrUnreleasedFilmsAreDropped() {
        // Seed 1 and seed 2 both point at 30: the strongest group signal, despite low popularity.
        when(movies.findRelated(1L)).thenReturn(List.of(listed(10, "2001-01-01", 90), listed(30, "2003-01-01", 1),
                listed(2, "2002-01-01", 50) /* a seed itself: logged */));
        when(movies.findRelated(2L)).thenReturn(List.of(listed(30, "2003-01-01", 1), listed(40, "2999-01-01", 99) /* unreleased */,
                listed(50, "", 99) /* undated */));
        when(movies.getFacts(anyLong())).thenAnswer(inv -> facts(inv.getArgument(0), 110));

        List<MovieFacts> result = pool.build(List.of(1L, 2L), Set.of(1L, 2L), NightFilters.NONE);

        assertThat(result).extracting(MovieFacts::tmdbId).containsExactly(30L, 10L);
    }

    @Test
    void runtimeLimit_dropsLongAndUnknownRuntimes() {
        when(movies.findRelated(1L)).thenReturn(List.of(listed(10, "2001-01-01", 3), listed(20, "2001-01-01", 2), listed(30, "2001-01-01", 1)));
        when(movies.getFacts(10L)).thenReturn(facts(10, 95));
        when(movies.getFacts(20L)).thenReturn(facts(20, 170));
        when(movies.getFacts(30L)).thenReturn(facts(30, null));

        assertThat(pool.build(List.of(1L), Set.of(1L), new NightFilters(Mood.NONE, 120, null, null, false))).extracting(MovieFacts::tmdbId).containsExactly(10L);
        // No limit: unknown runtimes are fine.
        assertThat(pool.build(List.of(1L), Set.of(1L), NightFilters.NONE)).hasSize(3);
    }

    @Test
    void failedLookups_shrinkThePool_insteadOfFailingIt() {
        when(movies.findRelated(1L)).thenThrow(new RuntimeException("TMDB down"));
        when(movies.findRelated(2L)).thenReturn(List.of(listed(10, "2001-01-01", 2), listed(20, "2001-01-01", 1)));
        when(movies.getFacts(10L)).thenThrow(new RuntimeException("404"));
        when(movies.getFacts(20L)).thenReturn(facts(20, 100));

        assertThat(pool.build(List.of(1L, 2L), Set.of(), NightFilters.NONE)).extracting(MovieFacts::tmdbId).containsExactly(20L);
    }

    @Test
    void poolIsCappedAt40() {
        when(movies.findRelated(1L)).thenReturn(java.util.stream.LongStream.rangeClosed(100, 200)
                .mapToObj(id -> listed(id, "2001-01-01", id)).toList());
        when(movies.getFacts(anyLong())).thenAnswer(inv -> facts(inv.getArgument(0), 100));

        assertThat(pool.build(List.of(1L), Set.of(), NightFilters.NONE)).hasSize(CandidatePool.MAX_POOL);
    }

    // ---- moods ----

    private static final long ROMANCE = 10749L;

    private static NightFilters mood(String text) {
        return new NightFilters(Mood.parse(text), null, null, null, false);
    }
    private static final long DRAMA = 18L;

    private static TmdbListMovie film(long id, List<Long> genres, String language, double popularity) {
        return new TmdbListMovie(id, "Film " + id, "2001-01-01", "/" + id + ".jpg", genres, popularity, language);
    }

    private static MovieFacts facts(long id, Integer runtime, String language) {
        return new MovieFacts(id, "Film " + id, 2010, List.of("Romance"), runtime, "Plot", "/" + id + ".jpg", language);
    }

    private static RankedEntry ranked(int rank, long tmdbId, List<String> genres, ReviewTier tier) {
        return new RankedEntry(rank, (long) rank, (long) rank, tmdbId, "Ranked " + tmdbId, 2010, null, genres, tier,
                9.0 - rank, null, null, null, null, List.of(), 1);
    }

    // #1 a liked sci-fi film, #2 a liked Chinese romance, #3 a romance that was only "fine".
    private static UserTaste mixedTaste() {
        return new UserTaste(7L, List.of(
                ranked(1, 1, List.of("Science Fiction"), ReviewTier.LIKED),
                ranked(2, 2, List.of("Romance", "Drama"), ReviewTier.LIKED),
                ranked(3, 3, List.of("Romance"), ReviewTier.FINE)), List.of());
    }

    @Test
    void likedFilmThatFitsTheMood_seedsThePool_andRelatedFilmsMustFitToo() {
        when(movies.getFacts(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return facts(id, 110, id == 2 ? "zh" : "en");
        });
        when(movies.findRelated(2L)).thenReturn(List.of(
                film(20, List.of(ROMANCE, DRAMA), "zh", 5),
                film(21, List.of(ROMANCE), "en", 99) /* wrong language */,
                film(22, List.of(DRAMA), "cn", 99) /* not a romance */,
                film(23, List.of(ROMANCE), "cn", 1) /* Cantonese counts as Chinese */));
        when(movies.discover(any())).thenReturn(List.of());

        CandidatePool.Pool result = pool.forGroup(List.of(mixedTaste()), mood("chinese romance"));

        assertThat(result.source()).isEqualTo(CandidatePool.Source.MOOD_FAVOURITES);
        assertThat(result.moodSeeds()).extracting(RankedEntry::tmdbId).containsExactly(2L);
        assertThat(result.films()).extracting(MovieFacts::tmdbId).containsExactly(20L, 23L);
        // Neither the sci-fi favourite nor the merely "fine" romance seeds anything.
        verify(movies, never()).findRelated(1L);
        verify(movies, never()).findRelated(3L);
    }

    @Test
    void noLikedFilmFits_popularMatchesAreSearched_mostPopularFirst() {
        UserTaste sciFiOnly = new UserTaste(7L, List.of(ranked(1, 1, List.of("Science Fiction"), ReviewTier.LIKED),
                ranked(2, 2, List.of("Adventure"), ReviewTier.LIKED)), List.of());
        when(movies.discover(any())).thenAnswer(inv -> {
            MultiValueMap<String, String> params = inv.getArgument(0);
            if (!"1".equals(params.getFirst("page"))) return List.of();
            return "zh".equals(params.getFirst("with_original_language"))
                    ? List.of(film(30, List.of(ROMANCE), "zh", 50), film(31, List.of(ROMANCE), "zh", 90), film(2, List.of(ROMANCE), "zh", 99) /* logged */)
                    : List.of(film(32, List.of(ROMANCE), "cn", 70), film(33, List.of(ROMANCE), "cn", 80));
        });
        when(movies.getFacts(anyLong())).thenAnswer(inv -> facts(inv.getArgument(0), 120, "zh"));
        when(movies.getFacts(33L)).thenReturn(facts(33, 170, "cn")); // past the limit

        CandidatePool.Pool result = pool.forGroup(List.of(sciFiOnly), new NightFilters(Mood.parse("Chinese romance"), 140, null, null, false));

        assertThat(result.source()).isEqualTo(CandidatePool.Source.MOOD_POPULAR);
        assertThat(result.films()).extracting(MovieFacts::tmdbId).containsExactly(31L, 32L, 30L);
        verify(movies, never()).findRelated(anyLong());
    }

    @Test
    void tooFewFitsFromFavourites_areToppedUpWithPopularMatches_afterThem() {
        when(movies.getFacts(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return facts(id, 110, id == 2 ? "zh" : "en");
        });
        when(movies.findRelated(2L)).thenReturn(List.of(film(20, List.of(ROMANCE), "zh", 1)));
        when(movies.discover(any())).thenAnswer(inv -> "1".equals(((MultiValueMap<String, String>) inv.getArgument(0)).getFirst("page"))
                ? List.of(film(40, List.of(ROMANCE), "zh", 90), film(20, List.of(ROMANCE), "zh", 80) /* already in */)
                : List.of());

        CandidatePool.Pool result = pool.forGroup(List.of(mixedTaste()), mood("chinese romance"));

        assertThat(result.source()).isEqualTo(CandidatePool.Source.MOOD_FAVOURITES);
        assertThat(result.films()).extracting(MovieFacts::tmdbId).containsExactly(20L, 40L);
    }

    @Test
    void moodWithNoFilter_seedsFromEveryonesTopThree_asBefore() {
        when(movies.findRelated(anyLong())).thenReturn(List.of());

        CandidatePool.Pool result = pool.forGroup(List.of(AiTestSupport.taste(7L, 15, LocalDate.of(2026, 10, 1))), mood("chill"));

        assertThat(result.source()).isEqualTo(CandidatePool.Source.TASTE);
        verify(movies).findRelated(1001L);
        verify(movies).findRelated(1003L);
        verify(movies, never()).findRelated(1004L);
        verify(movies, never()).discover(any());
    }

    @Test
    void discoverParams_askForTheMoodByPopularity_withinTheLimit() {
        MultiValueMap<String, String> params = CandidatePool.discoverParams(
                new NightFilters(Mood.parse("romantic comedy"), 140, null, null, false), "fr", 2, LocalDate.of(2026, 11, 28));

        assertThat(params.toSingleValueMap()).containsEntry("sort_by", "popularity.desc")
                .containsEntry("with_genres", "35,10749")
                .containsEntry("with_original_language", "fr")
                .containsEntry("with_runtime.lte", "140")
                .containsEntry("primary_release_date.lte", "2026-11-28")
                .doesNotContainKey("primary_release_date.gte")
                .containsEntry("vote_count.gte", String.valueOf(CandidatePool.DISCOVER_MIN_VOTES))
                .containsEntry("page", "2");
    }

    @Test
    void discoverParams_yearRange_boundsTheReleaseDate_butNeverPastToday() {
        LocalDate today = LocalDate.of(2026, 11, 28);
        MultiValueMap<String, String> nineties = CandidatePool.discoverParams(new NightFilters(Mood.NONE, null, 1990, 1999, false), null, 1, today);
        MultiValueMap<String, String> recent = CandidatePool.discoverParams(new NightFilters(Mood.NONE, null, 2020, 2030, false), null, 1, today);

        assertThat(nineties.toSingleValueMap()).containsEntry("primary_release_date.gte", "1990-01-01")
                .containsEntry("primary_release_date.lte", "1999-12-31").doesNotContainKey("with_genres").doesNotContainKey("with_original_language");
        assertThat(recent.toSingleValueMap()).containsEntry("primary_release_date.gte", "2020-01-01")
                .containsEntry("primary_release_date.lte", "2026-11-28");
    }

    @Test
    void yearRange_dropsRelatedFilmsOutsideIt_andTopsUpWithPopularOnesInIt() {
        UserTaste taste = new UserTaste(7L, List.of(ranked(1, 1, List.of("Drama"), ReviewTier.LIKED)), List.of());
        when(movies.findRelated(1L)).thenReturn(List.of(
                new TmdbListMovie(10L, "Old", "1985-01-01", null, List.of(), 90, "en"),
                new TmdbListMovie(11L, "Nineties", "1994-06-01", null, List.of(), 10, "en")));
        when(movies.discover(any())).thenAnswer(inv -> "1".equals(((MultiValueMap<String, String>) inv.getArgument(0)).getFirst("page"))
                ? List.of(new TmdbListMovie(12L, "Also nineties", "1997-01-01", null, List.of(), 50, "en"),
                          new TmdbListMovie(13L, "Mislabelled", "2004-01-01", null, List.of(), 60, "en") /* outside: dropped */)
                : List.of());
        when(movies.getFacts(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            return new MovieFacts(id, "Film " + id, id == 11 ? 1994 : 1997, List.of("Drama"), 100, "Plot", null, "en");
        });

        CandidatePool.Pool result = pool.forGroup(List.of(taste), new NightFilters(Mood.NONE, null, 1990, 1999, false));

        assertThat(result.source()).isEqualTo(CandidatePool.Source.TASTE);
        assertThat(result.films()).extracting(MovieFacts::tmdbId).containsExactly(11L, 12L);
    }

    @Test
    void includeWatched_allowsLoggedFilms_andTheSeedsThemselves_butNeverADislikedOne() {
        UserTaste taste = new UserTaste(7L, List.of(
                ranked(1, 1, List.of("Drama"), ReviewTier.LIKED),
                ranked(2, 2, List.of("Drama"), ReviewTier.FINE),
                ranked(3, 3, List.of("Drama"), ReviewTier.DISLIKED)), List.of());
        // Film 2 (logged, "fine") and film 3 (logged, disliked) both show up as related to film 1.
        when(movies.findRelated(anyLong())).thenReturn(List.of());
        when(movies.findRelated(1L)).thenReturn(List.of(listed(2, "2002-01-01", 50), listed(3, "2003-01-01", 99), listed(20, "2004-01-01", 1)));
        when(movies.getFacts(anyLong())).thenAnswer(inv -> facts(inv.getArgument(0), 100));

        List<Long> watched = pool.forGroup(List.of(taste), new NightFilters(Mood.NONE, null, null, null, true))
                .films().stream().map(MovieFacts::tmdbId).toList();
        List<Long> unwatched = pool.forGroup(List.of(taste), NightFilters.NONE).films().stream().map(MovieFacts::tmdbId).toList();

        // Related first (2, 20), then the seeds themselves as rewatches (1; 3 is disliked).
        assertThat(watched).containsExactly(2L, 20L, 1L);
        assertThat(unwatched).containsExactly(20L);
    }
}
