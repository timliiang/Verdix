package io.github.timliiang.movie;

import io.github.timliiang.common.config.CacheConfig;
import io.github.timliiang.movie.tmdb.TmdbClient;
import io.github.timliiang.movie.tmdb.TmdbDiscoverResponse;
import io.github.timliiang.movie.tmdb.TmdbListMovie;
import io.github.timliiang.movie.tmdb.TmdbGenre;
import io.github.timliiang.movie.tmdb.TmdbMovieDetail;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional
@AllArgsConstructor
public class MovieService {

    private final MovieRepository movieRepository;
    private final TmdbClient tmdbClient;

    public Movie getOrFetchMovie(Long tmdbId) {
        return movieRepository.findByTmdbId(tmdbId)
                .orElseGet(() -> {
                    TmdbMovieDetail detail = tmdbClient.getMovieById(tmdbId);
                    return movieRepository.save(mapToEntity(detail));
                });
    }

    // Read-only: the film page uses this to find Verdix's own data for a film. Unlike
    // getOrFetchMovie it never inserts, so a film enters the movies table only through a review.
    @Transactional(readOnly = true)
    public Optional<Movie> findStored(Long tmdbId) {
        return movieRepository.findByTmdbId(tmdbId);
    }

    // A film's facts from TMDB, without touching the movies table (unlike getOrFetchMovie, which
    // inserts). The AI features describe films the member may never review, such as movie-night
    // candidates, and those must not fill the table. Cached: see CacheConfig.MOVIE_FACTS.
    @Cacheable(CacheConfig.MOVIE_FACTS)
    @Transactional(readOnly = true)
    public MovieFacts getFacts(Long tmdbId) {
        TmdbMovieDetail d = tmdbClient.getMovieById(tmdbId);
        Integer runtime = d.runtime() == null || d.runtime() <= 0 ? null : d.runtime();
        List<String> genres = d.genres() == null ? List.of() : d.genres().stream().map(TmdbGenre::name).toList();
        return new MovieFacts(d.id(), d.title(), parseYear(d.releaseDate()), genres, runtime, d.overview(), d.posterPath(), d.originalLanguage());
    }

    // Films TMDB links to this one: its recommendations, then its similar films, without repeats,
    // recommendations first because they come from what viewers actually watched together.
    @Cacheable(CacheConfig.RELATED)
    @Transactional(readOnly = true)
    public List<TmdbListMovie> findRelated(Long tmdbId) {
        Map<Long, TmdbListMovie> byId = new LinkedHashMap<>();
        for (TmdbDiscoverResponse page : List.of(tmdbClient.getRecommendations(tmdbId), tmdbClient.getSimilar(tmdbId))) {
            if (page == null || page.results() == null) continue;
            page.results().forEach(m -> byId.putIfAbsent(m.id(), m));
        }
        return new ArrayList<>(byId.values());
    }

    // One page of TMDB's /discover/movie, as raw list films. Movie night uses it to find popular
    // films for a mood nobody's list has (CandidatePool). Not cached: movie night isn't either, and
    // the parameters (mood, language, runtime, page) rarely repeat exactly.
    @Transactional(readOnly = true)
    public List<TmdbListMovie> discover(MultiValueMap<String, String> params) {
        TmdbDiscoverResponse page = tmdbClient.discover(params);
        return page == null || page.results() == null ? List.of() : page.results();
    }

    public Page<Movie> listMovies(Pageable pageable) {
        return movieRepository.findAll(pageable);
    }

    private Movie mapToEntity(TmdbMovieDetail detail) {
        Movie movie = new Movie();
        movie.setTmdbId(detail.id());
        movie.setTitle(detail.title());
        movie.setPosterPath(detail.posterPath());
        movie.setOverview(detail.overview());
        movie.setReleaseYear(parseYear(detail.releaseDate()));
        movie.setGenres(detail.genres().stream()
                .map(TmdbGenre::name)
                .toList());
        return movie;
    }

    private Integer parseYear(String releaseDate) {
        if (releaseDate == null || releaseDate.isBlank()) return null;
        return Integer.parseInt(releaseDate.substring(0, 4));
    }
}
