package io.github.timliiang.ai.service;

import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.movie.tmdb.TmdbListMovie;
import io.github.timliiang.review.ReviewTier;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import java.util.stream.Collectors;

// The films a movie night may choose from, built in Java before the model is involved.
//
// Why not let the model suggest films: it would suggest films from memory, which may not exist,
// may be ones someone already logged, or may run three hours past the limit. Building the pool here
// makes every constraint a hard filter, and turns "pick a film" into "pick one of these 40", which
// AiGateway can then verify id by id.
//
// Which films seed the pool depends on the mood (Mood.parse):
//
//   no mood filter      TASTE: each participant's top 3 films.
//   a liked film fits   MOOD_FAVOURITES: each participant's best "liked it" films that fit the mood
//                       (up to 3 each), and only related films that fit it too. "Chinese romance"
//                       with a loved Chinese romance in someone's list means films like that one.
//                       Too few of those, and the popular matches below fill the rest.
//   nothing fits        MOOD_POPULAR: nobody has liked a film like this, so there is no taste to
//                       start from. TMDB's discover search for the mood, most popular first.
//
// From seeds, the steps are:
//   1. related   TMDB's recommendations + similar films for every seed (MovieService, cached)
//   2. score     how many seeds point at a film; ties by TMDB popularity. A film related to
//                everyone's favourites is a group fit before the model reads a word.
//   3. exclude   anything any participant has logged (with includeWatched: only what anyone
//                disliked), unreleased films, and films outside the mood or the year range
//   4. details   runtime, genres and synopsis for the best 40 (MovieService.getFacts, cached),
//                then the runtime limit and the year range again, now from the details
//   5. rewatches with includeWatched, the seeds themselves too: a favourite is a fair rewatch
//   6. top up    a mood or a year range can leave too few; the popular matches fill the rest
@Slf4j
@Component
@AllArgsConstructor
public class CandidatePool {

    static final int SEEDS_PER_PERSON = 3;
    static final int MAX_SEEDS = 8;
    static final int MAX_POOL = 40;
    // With a mood or a year range, fewer fitting films than this from the seeds, and the popular
    // matches are added after them: the model needs some choice for a group fit, and a single
    // obscure seed can leave only two or three related films in the right genre, language or years.
    static final int MIN_FILTERED_POOL = 10;
    // Ranked films carry genres but no language, so for a mood with a language the "liked it" films
    // in the right genre have their language looked up (cached). This caps those lookups per person.
    static final int LANGUAGE_CHECKS = 10;
    // TMDB discover pages to read per language for MOOD_POPULAR: 2 x 20 films leaves room for the
    // ones already logged and the ones past the runtime limit.
    static final int DISCOVER_PAGES = 2;
    // Without a vote floor, "most popular" in a narrow genre and language still surfaces entries
    // almost nobody has seen; popularity is a recent-traffic measure, not a quality one.
    static final int DISCOVER_MIN_VOTES = 50;
    // At most this many TMDB detail lookups in flight at once. TMDB allows roughly 40 requests a
    // second per IP; staying well under it leaves room for everyone else's page loads.
    static final int PARALLEL_LOOKUPS = 8;

    public enum Source { TASTE, MOOD_FAVOURITES, MOOD_POPULAR }

    // films: best first. moodSeeds: the liked films a MOOD_FAVOURITES pool grew from (else empty).
    public record Pool(List<MovieFacts> films, Source source, List<RankedEntry> moodSeeds) {}

    private final MovieService movieService;

    public Pool forGroup(List<UserTaste> tastes, NightFilters filters) {
        // Without includeWatched, nothing anyone has logged. With it, a rewatch is fine, but never
        // a film someone in the group actively disliked.
        Set<Long> excluded = new HashSet<>();
        for (UserTaste t : tastes) {
            t.entries().stream()
                    .filter(e -> !filters.includeWatched() || e.tier() == ReviewTier.DISLIKED)
                    .forEach(e -> excluded.add(e.tmdbId()));
        }

        Mood mood = filters.mood();
        List<RankedEntry> seeds;
        Source source;
        if (!mood.filters()) {
            seeds = tastes.stream().flatMap(t -> t.top(SEEDS_PER_PERSON).stream()).toList();
            source = Source.TASTE;
        } else {
            seeds = moodSeeds(tastes, mood);
            if (seeds.isEmpty()) return new Pool(popular(filters, excluded, Set.of()), Source.MOOD_POPULAR, List.of());
            source = Source.MOOD_FAVOURITES;
        }

        List<MovieFacts> films = new ArrayList<>(build(seeds.stream().map(RankedEntry::tmdbId).toList(), excluded, filters));
        Set<Long> have = films.stream().map(MovieFacts::tmdbId).collect(Collectors.toCollection(HashSet::new));
        if (filters.includeWatched()) {
            for (MovieFacts f : lookUpAll(seeds.stream().map(RankedEntry::tmdbId).distinct().toList())) {
                if (!excluded.contains(f.tmdbId()) && filters.fitsDetails(f) && have.add(f.tmdbId())) films.add(f);
            }
        }
        if (filters.narrows() && films.size() < MIN_FILTERED_POOL) {
            popular(filters, excluded, have).stream().limit(MAX_POOL - films.size()).forEach(films::add);
        }
        return new Pool(List.copyOf(films), source, source == Source.MOOD_FAVOURITES ? seeds : List.of());
    }

    // Each participant's best "liked it" films that fit the mood, up to SEEDS_PER_PERSON each.
    // Only LIKED counts: a romance someone rated "it was fine" is no evidence they want more of it.
    List<RankedEntry> moodSeeds(List<UserTaste> tastes, Mood mood) {
        List<RankedEntry> seeds = new ArrayList<>();
        for (UserTaste taste : tastes) {
            List<RankedEntry> fits = taste.entries().stream()
                    .filter(e -> e.tier() == ReviewTier.LIKED && mood.matchesGenreNames(e.genres()))
                    .limit(mood.hasLanguage() ? LANGUAGE_CHECKS : SEEDS_PER_PERSON)
                    .toList();
            if (mood.hasLanguage()) {
                Set<Long> inLanguage = lookUpAll(fits.stream().map(RankedEntry::tmdbId).toList()).stream()
                        .filter(f -> mood.matchesLanguage(f.originalLanguage()))
                        .map(MovieFacts::tmdbId)
                        .collect(Collectors.toSet());
                fits = fits.stream().filter(e -> inLanguage.contains(e.tmdbId())).toList();
            }
            fits.stream().limit(SEEDS_PER_PERSON).forEach(seeds::add);
        }
        return seeds;
    }

    // seeds: tmdb ids, best first. alreadyLogged: tmdb ids nobody wants suggested back.
    List<MovieFacts> build(List<Long> seeds, Set<Long> alreadyLogged, NightFilters filters) {
        record Score(TmdbListMovie film, int hits) {}
        Map<Long, Score> scores = new HashMap<>();
        String today = LocalDate.now().toString();

        for (Long seed : seeds.stream().distinct().limit(MAX_SEEDS).toList()) {
            for (TmdbListMovie film : related(seed)) {
                if (film.id() == null || alreadyLogged.contains(film.id()) || !released(film, today) || !filters.fits(film)) continue;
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

        return lookUpAll(best).stream().filter(filters::fitsDetails).toList();
    }

    // The most popular released films that fit the mood and years, aren't excluded, and (by TMDB's
    // own runtime filter, then checked again from the details) fit the limit. skip: already in the pool.
    // One search per language, because TMDB's with_original_language takes a single language;
    // popularity is one global scale, so the results merge cleanly.
    List<MovieFacts> popular(NightFilters filters, Set<Long> excluded, Set<Long> skip) {
        Mood mood = filters.mood();
        LocalDate today = LocalDate.now();
        Map<Long, TmdbListMovie> found = new LinkedHashMap<>();
        List<String> languages = mood.languages().isEmpty() ? Collections.singletonList(null) : List.copyOf(mood.languages());
        for (String language : languages) {
            for (int page = 1; page <= DISCOVER_PAGES; page++) {
                for (TmdbListMovie film : discover(discoverParams(filters, language, page, today))) {
                    if (film.id() == null || excluded.contains(film.id()) || skip.contains(film.id())) continue;
                    if (!released(film, today.toString()) || !filters.fits(film)) continue;
                    found.putIfAbsent(film.id(), film);
                }
            }
        }
        List<Long> best = found.values().stream()
                .sorted(Comparator.comparingDouble(TmdbListMovie::popularity).reversed().thenComparing(TmdbListMovie::id))
                .limit(MAX_POOL)
                .map(TmdbListMovie::id)
                .toList();
        return lookUpAll(best).stream().filter(filters::fitsDetails).toList();
    }

    // Package-private for tests: what is asked of TMDB is the part most worth pinning down.
    static MultiValueMap<String, String> discoverParams(NightFilters filters, String language, int page, LocalDate today) {
        Mood mood = filters.mood();
        // Released by today, and inside the year range: its end, if that comes first.
        LocalDate latest = filters.toYear() != null && filters.toYear() < today.getYear() ? LocalDate.of(filters.toYear(), 12, 31) : today;
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("include_adult", "false");
        params.add("include_video", "false");
        params.add("language", "en-US");
        params.add("sort_by", "popularity.desc");
        params.add("vote_count.gte", String.valueOf(DISCOVER_MIN_VOTES));
        if (filters.fromYear() != null) params.add("primary_release_date.gte", filters.fromYear() + "-01-01");
        params.add("primary_release_date.lte", latest.toString());
        params.add("page", String.valueOf(page));
        if (!mood.genreIds().isEmpty()) {
            // Comma is AND in TMDB: a romantic comedy must be both. Sorted so the URL is stable.
            params.add("with_genres", mood.genreIds().stream().sorted().map(String::valueOf).collect(Collectors.joining(",")));
        }
        if (language != null) params.add("with_original_language", language);
        if (filters.maxRuntime() != null) params.add("with_runtime.lte", String.valueOf(filters.maxRuntime()));
        return params;
    }

    // TMDB dates are ISO yyyy-MM-dd, so text order is date order. "" is undated.
    private static boolean released(TmdbListMovie film, String today) {
        return film.releaseDate() != null && !film.releaseDate().isBlank() && film.releaseDate().compareTo(today) <= 0;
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

    private List<TmdbListMovie> discover(MultiValueMap<String, String> params) {
        try {
            return movieService.discover(params);
        } catch (RuntimeException e) {
            // Same as a related lookup: one failed page shrinks the pool instead of failing it.
            log.warn("Discover page unavailable: {}", e.getMessage());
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
