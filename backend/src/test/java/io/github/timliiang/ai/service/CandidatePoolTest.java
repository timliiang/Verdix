package io.github.timliiang.ai.service;

import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.movie.tmdb.TmdbListMovie;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class CandidatePoolTest {

    private final MovieService movies = mock(MovieService.class);
    private final CandidatePool pool = new CandidatePool(movies);

    private static TmdbListMovie listed(long id, String date, double popularity) {
        return new TmdbListMovie(id, "Film " + id, date, "/" + id + ".jpg", List.of(), popularity);
    }

    private static MovieFacts facts(long id, Integer runtime) {
        return new MovieFacts(id, "Film " + id, 2010, List.of("Drama"), runtime, "Plot", "/" + id + ".jpg");
    }

    @Test
    void filmsRelatedToSeveralSeeds_rankFirst_andLoggedOrUnreleasedFilmsAreDropped() {
        // Seed 1 and seed 2 both point at 30: the strongest group signal, despite low popularity.
        when(movies.findRelated(1L)).thenReturn(List.of(listed(10, "2001-01-01", 90), listed(30, "2003-01-01", 1),
                listed(2, "2002-01-01", 50) /* a seed itself: logged */));
        when(movies.findRelated(2L)).thenReturn(List.of(listed(30, "2003-01-01", 1), listed(40, "2999-01-01", 99) /* unreleased */,
                listed(50, "", 99) /* undated */));
        when(movies.getFacts(anyLong())).thenAnswer(inv -> facts(inv.getArgument(0), 110));

        List<MovieFacts> result = pool.build(List.of(1L, 2L), Set.of(1L, 2L), null);

        assertThat(result).extracting(MovieFacts::tmdbId).containsExactly(30L, 10L);
    }

    @Test
    void runtimeLimit_dropsLongAndUnknownRuntimes() {
        when(movies.findRelated(1L)).thenReturn(List.of(listed(10, "2001-01-01", 3), listed(20, "2001-01-01", 2), listed(30, "2001-01-01", 1)));
        when(movies.getFacts(10L)).thenReturn(facts(10, 95));
        when(movies.getFacts(20L)).thenReturn(facts(20, 170));
        when(movies.getFacts(30L)).thenReturn(facts(30, null));

        assertThat(pool.build(List.of(1L), Set.of(1L), 120)).extracting(MovieFacts::tmdbId).containsExactly(10L);
        // No limit: unknown runtimes are fine.
        assertThat(pool.build(List.of(1L), Set.of(1L), null)).hasSize(3);
    }

    @Test
    void failedLookups_shrinkThePool_insteadOfFailingIt() {
        when(movies.findRelated(1L)).thenThrow(new RuntimeException("TMDB down"));
        when(movies.findRelated(2L)).thenReturn(List.of(listed(10, "2001-01-01", 2), listed(20, "2001-01-01", 1)));
        when(movies.getFacts(10L)).thenThrow(new RuntimeException("404"));
        when(movies.getFacts(20L)).thenReturn(facts(20, 100));

        assertThat(pool.build(List.of(1L, 2L), Set.of(), null)).extracting(MovieFacts::tmdbId).containsExactly(20L);
    }

    @Test
    void poolIsCappedAt40() {
        when(movies.findRelated(1L)).thenReturn(java.util.stream.LongStream.rangeClosed(100, 200)
                .mapToObj(id -> listed(id, "2001-01-01", id)).toList());
        when(movies.getFacts(anyLong())).thenAnswer(inv -> facts(inv.getArgument(0), 100));

        assertThat(pool.build(List.of(1L), Set.of(), null)).hasSize(CandidatePool.MAX_POOL);
    }
}
