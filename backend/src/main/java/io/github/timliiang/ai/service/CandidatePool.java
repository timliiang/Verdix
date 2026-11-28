package io.github.timliiang.ai.service;

import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.movie.tmdb.TmdbListMovie;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

// The films a movie night may choose from, built in Java before the model is involved.
//
// Why not let the model suggest films: it would suggest films from memory, which may not exist,
// may be ones someone already logged, or may run three hours past the limit. Building the pool here
// makes every constraint a hard filter, and turns "pick a film" into "pick one of these 40", which
// AiGateway can then verify id by id.
//
//   1. seeds     each participant's top 3 films
//   2. related   TMDB's recommendations + similar films for every seed (MovieService, cached)
//   3. score     how many seeds point at a film; ties by TMDB popularity. A film related to
//                everyone's favourites is a group fit before the model reads a word.
//   4. exclude   anything any participant has logged, and unreleased films
//   5. details   runtime, genres and synopsis for the best 40 (MovieService.getFacts, cached),
//                then the runtime limit
@Slf4j
@Component
@AllArgsConstructor
public class CandidatePool {

    static final int SEEDS_PER_PERSON = 3;
    static final int MAX_SEEDS = 8;
    static final int MAX_POOL = 40;
    // At most this many TMDB detail lookups in flight at once. TMDB allows roughly 40 requests a
    // second per IP; staying well under it leaves room for everyone else's page loads.
    static final int PARALLEL_LOOKUPS = 8;

    private final MovieService movieService;

    // seeds: tmdb ids, best first. alreadyLogged: tmdb ids nobody wants suggested back.
    public List<MovieFacts> build(List<Long> seeds, Set<Long> alreadyLogged, Integer maxRuntime) {
        record Score(TmdbListMovie film, int hits) {}
        Map<Long, Score> scores = new HashMap<>();
        String today = LocalDate.now().toString();

        for (Long seed : seeds.stream().distinct().limit(MAX_SEEDS).toList()) {
            for (TmdbListMovie film : related(seed)) {
                if (film.id() == null || alreadyLogged.contains(film.id())) continue;
                // TMDB dates are ISO yyyy-MM-dd, so text order is date order. "" is undated.
                if (film.releaseDate() == null || film.releaseDate().isBlank() || film.releaseDate().compareTo(today) > 0) continue;
                scores.merge(film.id(), new Score(film, 1), (a, b) -> new Score(a.film(), a.hits() + 1));
            }
        }

        List<Long> best = scores.values().stream()
                .sorted(Comparator.comparingInt(Score::hits).reversed()
                        .thenComparing(s -> s.film().popularity(), Comparator.reverseOrder())
                        .thenComparing(s -> s.film().id()))
                .limit(MAX_POOL)
                .map(s -> s.film().id())
                .toList();

        return lookUpAll(best).stream()
                .filter(f -> maxRuntime == null || (f.runtime() != null && f.runtime() <= maxRuntime))
                .toList();
    }

    private List<TmdbListMovie> related(Long seed) {
        try {
            return movieService.findRelated(seed);
        } catch (RuntimeException e) {
            // One seed's lookup failing leaves the others; the pool is just a little smaller.
            log.warn("Related films for {} unavailable: {}", seed, e.getMessage());
            return List.of();
        }
    }

    // The details for each id, fetched in parallel, in the same order. Virtual threads make one
    // thread per lookup cheap (they park while waiting on the network instead of holding an OS
    // thread); the semaphore caps how many hit TMDB at once. A failed lookup drops that film.
    private List<MovieFacts> lookUpAll(Collection<Long> ids) {
        Semaphore permits = new Semaphore(PARALLEL_LOOKUPS);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<MovieFacts>> pending = ids.stream()
                    .map(id -> pool.submit((Callable<MovieFacts>) () -> {
                        permits.acquire();
                        try {
                            return movieService.getFacts(id);
                        } catch (RuntimeException e) {
                            log.debug("Skipping candidate {}: {}", id, e.getMessage());
                            return null;
                        } finally {
                            permits.release();
                        }
                    }))
                    .toList();
            return pending.stream().map(CandidatePool::join).filter(Objects::nonNull).toList();
        }
    }

    private static MovieFacts join(Future<MovieFacts> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException e) {
            return null;
        }
    }
}
