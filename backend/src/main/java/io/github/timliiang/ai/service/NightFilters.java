package io.github.timliiang.ai.service;

import io.github.timliiang.ai.dto.MovieNightRequest;
import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.movie.tmdb.TmdbListMovie;

// Everything a movie night narrows its films by, in one value, so CandidatePool takes one argument
// instead of a list that grows with every new option. All of it is optional.
//
//   mood            genres and languages (Mood.parse); no filter for words it doesn't know
//   maxRuntime      minutes
//   fromYear/toYear release years, inclusive, either end open
//   includeWatched  films someone has logged may be picked (a rewatch), unless anyone in the group
//                   rated them "didn't like it"
public record NightFilters(Mood mood, Integer maxRuntime, Integer fromYear, Integer toYear, boolean includeWatched) {

    public static final NightFilters NONE = new NightFilters(Mood.NONE, null, null, null, false);

    public static NightFilters of(MovieNightRequest r) {
        return new NightFilters(Mood.parse(r.mood()), r.maxRuntime(), r.fromYear(), r.toYear(), Boolean.TRUE.equals(r.includeWatched()));
    }

    public boolean hasYears() {
        return fromYear != null || toYear != null;
    }

    // True when the pool is narrower than "related to our favourites": then it may run short and
    // need the popular matches to fill it (CandidatePool.MIN_FILTERED_POOL).
    public boolean narrows() {
        return mood.filters() || hasYears();
    }

    public boolean fitsYear(Integer year) {
        if (!hasYears()) return true;
        if (year == null) return false;
        return (fromYear == null || year >= fromYear) && (toYear == null || year <= toYear);
    }

    // List films carry an ISO date ("2001-07-20"); "" or null is undated, and fails a year range.
    public boolean fitsYear(TmdbListMovie film) {
        if (!hasYears()) return true;
        String date = film.releaseDate();
        return date != null && date.length() >= 4 && fitsYear(Integer.parseInt(date.substring(0, 4)));
    }

    // The list-level check, before any details are fetched: genre, language and year.
    public boolean fits(TmdbListMovie film) {
        return mood.matches(film) && fitsYear(film);
    }

    // The detail-level check, once runtime and year are known for sure.
    public boolean fitsDetails(MovieFacts f) {
        return (maxRuntime == null || (f.runtime() != null && f.runtime() <= maxRuntime)) && fitsYear(f.releaseYear());
    }

    // "1990-2005", "1990 on", "up to 2005", for the prompt and error messages.
    public String describeYears() {
        if (fromYear != null && toYear != null) return fromYear.equals(toYear) ? String.valueOf(fromYear) : fromYear + "–" + toYear;
        if (fromYear != null) return fromYear + " on";
        if (toYear != null) return "up to " + toYear;
        return "";
    }
}
