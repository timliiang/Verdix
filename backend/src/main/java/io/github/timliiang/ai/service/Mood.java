package io.github.timliiang.ai.service;

import io.github.timliiang.movie.tmdb.TmdbListMovie;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// The part of a movie-night mood that can be a hard filter: TMDB genres and original languages.
//
// Why parse it at all: the model only ever chooses from CandidatePool's films, so a mood that is
// only written into the prompt can't help when the pool has nothing that fits ("chinese romance"
// over a pool seeded from sci-fi favourites). Turning the words it can recognise into filters lets
// the pool itself be built for the mood.
//
// Why a keyword table and not a model call: it is free, instant and predictable, and what it
// decides (which films are even possible) should not change between two identical requests. Words
// it doesn't know ("chill", "fun but not dumb") give no filter; the model still reads the full text.
//
//   genres     every named genre must be present (TMDB's with_genres=a,b is AND): "romantic
//              comedy" means both, not either.
//   languages  any one is enough: "chinese" is Mandarin (zh) or Cantonese (TMDB's code is cn).
public record Mood(String text, Set<Long> genreIds, Set<String> languages, List<String> languageNames) {

    // TMDB's movie genre ids and names. The names are what a member's ranked films carry.
    static final Map<Long, String> GENRE_NAMES = Map.ofEntries(
            Map.entry(28L, "Action"), Map.entry(12L, "Adventure"), Map.entry(16L, "Animation"),
            Map.entry(35L, "Comedy"), Map.entry(80L, "Crime"), Map.entry(99L, "Documentary"),
            Map.entry(18L, "Drama"), Map.entry(10751L, "Family"), Map.entry(14L, "Fantasy"),
            Map.entry(36L, "History"), Map.entry(27L, "Horror"), Map.entry(10402L, "Music"),
            Map.entry(9648L, "Mystery"), Map.entry(10749L, "Romance"), Map.entry(878L, "Science Fiction"),
            Map.entry(53L, "Thriller"), Map.entry(10752L, "War"), Map.entry(37L, "Western"));

    private record Genre(long id, List<String> words) {}

    private record Language(String name, List<String> codes, List<String> words) {}

    // Words are matched whole, after lower-casing and turning every non-letter into a space, so
    // "Sci-Fi" is "sci fi" and "rom-com!" is "rom com". "cry" and "scary" are two of the presets.
    private static final List<Genre> GENRES = List.of(
            new Genre(10749, List.of("romance", "romances", "romantic", "love story", "love stories", "rom com", "romcom")),
            new Genre(35, List.of("comedy", "comedies", "funny", "hilarious", "rom com", "romcom")),
            new Genre(27, List.of("horror", "scary", "spooky", "slasher")),
            new Genre(53, List.of("thriller", "thrillers", "suspense", "suspenseful")),
            new Genre(28, List.of("action")),
            new Genre(12, List.of("adventure", "adventures")),
            new Genre(16, List.of("animated", "animation", "cartoon", "anime")),
            new Genre(80, List.of("crime", "heist", "gangster", "mafia")),
            new Genre(99, List.of("documentary", "documentaries")),
            new Genre(18, List.of("drama", "dramas", "cry", "sad", "tearjerker")),
            new Genre(10751, List.of("family", "kids")),
            new Genre(14, List.of("fantasy")),
            new Genre(36, List.of("history", "historical", "period piece")),
            new Genre(10402, List.of("musical", "musicals")),
            new Genre(9648, List.of("mystery", "mysteries", "whodunit", "detective")),
            new Genre(878, List.of("sci fi", "scifi", "science fiction")),
            new Genre(10752, List.of("war")),
            new Genre(37, List.of("western", "westerns")));

    // TMDB uses ISO 639-1 codes, except "cn" for Cantonese.
    private static final List<Language> LANGUAGES = List.of(
            new Language("Chinese", List.of("zh", "cn"), List.of("chinese", "mandarin", "taiwanese")),
            new Language("Cantonese", List.of("cn"), List.of("cantonese", "hong kong")),
            new Language("Korean", List.of("ko"), List.of("korean", "k drama")),
            new Language("Japanese", List.of("ja"), List.of("japanese", "anime")),
            new Language("French", List.of("fr"), List.of("french")),
            new Language("Spanish", List.of("es"), List.of("spanish", "mexican")),
            new Language("Italian", List.of("it"), List.of("italian")),
            new Language("German", List.of("de"), List.of("german")),
            new Language("Hindi", List.of("hi"), List.of("hindi", "bollywood")),
            new Language("Tamil", List.of("ta"), List.of("tamil")),
            new Language("Telugu", List.of("te"), List.of("telugu")),
            new Language("Thai", List.of("th"), List.of("thai")),
            new Language("Vietnamese", List.of("vi"), List.of("vietnamese")),
            new Language("Indonesian", List.of("id"), List.of("indonesian")),
            new Language("Turkish", List.of("tr"), List.of("turkish")),
            new Language("Russian", List.of("ru"), List.of("russian")),
            new Language("Portuguese", List.of("pt"), List.of("portuguese", "brazilian")),
            new Language("Swedish", List.of("sv"), List.of("swedish")),
            new Language("Danish", List.of("da"), List.of("danish")),
            new Language("Norwegian", List.of("no"), List.of("norwegian")),
            new Language("Polish", List.of("pl"), List.of("polish")),
            new Language("Persian", List.of("fa"), List.of("persian", "iranian")),
            new Language("Arabic", List.of("ar"), List.of("arabic")));

    public static final Mood NONE = new Mood("", Set.of(), Set.of(), List.of());

    public static Mood parse(String text) {
        if (text == null || text.isBlank()) return NONE;
        String words = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", " ").strip() + " ";

        Set<Long> genres = new LinkedHashSet<>();
        for (Genre g : GENRES) if (g.words().stream().anyMatch(w -> words.contains(" " + w + " "))) genres.add(g.id());

        Set<String> codes = new LinkedHashSet<>();
        Map<String, Boolean> names = new LinkedHashMap<>();
        for (Language l : LANGUAGES) {
            if (l.words().stream().anyMatch(w -> words.contains(" " + w + " "))) {
                codes.addAll(l.codes());
                names.put(l.name(), true);
            }
        }
        return new Mood(text.strip(), Set.copyOf(genres), Set.copyOf(codes), List.copyOf(names.keySet()));
    }

    // True when the mood narrows the films at all; false for "chill" and for no mood.
    public boolean filters() {
        return !genreIds.isEmpty() || !languages.isEmpty();
    }

    public boolean hasLanguage() {
        return !languages.isEmpty();
    }

    // A member's ranked film, by its genre names. The language is checked separately: ranked films
    // don't carry one, so CandidatePool looks it up only for the few films that pass this.
    public boolean matchesGenreNames(List<String> genres) {
        if (genreIds.isEmpty()) return true;
        if (genres == null) return false;
        return genreIds.stream().allMatch(id -> genres.contains(GENRE_NAMES.get(id)));
    }

    public boolean matchesLanguage(String originalLanguage) {
        return languages.isEmpty() || (originalLanguage != null && languages.contains(originalLanguage));
    }

    // A film from one of TMDB's lists, which carry genre ids and the original language.
    public boolean matches(TmdbListMovie film) {
        boolean genresOk = genreIds.isEmpty() || (film.genreIds() != null && film.genreIds().containsAll(genreIds));
        return genresOk && matchesLanguage(film.originalLanguage());
    }

    // "Romance films in Chinese", for the prompt and for error messages.
    public String describe() {
        List<String> genres = new ArrayList<>();
        GENRES.forEach(g -> { if (genreIds.contains(g.id()) && !genres.contains(GENRE_NAMES.get(g.id()))) genres.add(GENRE_NAMES.get(g.id())); });
        String kind = genres.isEmpty() ? "films" : String.join(" and ", genres) + " films";
        return languageNames.isEmpty() ? kind : kind + " in " + String.join(" or ", languageNames);
    }
}
