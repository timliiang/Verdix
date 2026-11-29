package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.PromptContextBuilder.EntryFormat;
import io.github.timliiang.ai.context.PromptText;
import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.TasteStats;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.dto.MovieNightPick;
import io.github.timliiang.ai.dto.MovieNightRequest;
import io.github.timliiang.ai.dto.MovieNightResponse;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.security.AuthService;
import io.github.timliiang.user.User;
import io.github.timliiang.user.UserRepository;
import io.github.timliiang.user.UserVisibilityService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// "What should we watch tonight?": one film for a group, picked from a pool built in Java.
//
// Order matters: privacy first (before reading anyone's data), then minimum data, then the pool,
// then the model. Each step can stop the request before the next, more expensive, one runs.
//
// Minimum data: 3 ranked films per person. Pitches must cite a film from each person's list, and
// the pool is seeded from their top 3, or from their liked films that fit the mood (CandidatePool).
//
// Not cached: tonight's mood and runtime vary, and the pool shifts as TMDB's lists do.
@Service
@AllArgsConstructor
public class MovieNightService {

    static final int MIN_RANKED = 3;
    static final int MIN_CANDIDATES = 3;

    private final AuthService authService;
    private final UserVisibilityService visibility;
    private final UserRepository userRepository;
    private final TasteDataLoader loader;
    private final PromptContextBuilder context;
    private final CandidatePool candidatePool;
    private final AiGateway gateway;

    record Participant(String name, UserTaste taste) {}

    public MovieNightResponse pick(MovieNightRequest request) {
        Long requesterId = authService.getCurrentUserId();
        // The requester always comes, first; duplicates in the list collapse.
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(requesterId);
        if (request.participantUserIds() != null) ids.addAll(request.participantUserIds());

        visibility.requireVisible(requesterId, ids);
        List<Participant> people = participants(ids);

        NightFilters filters = NightFilters.of(request);
        CandidatePool.Pool pool = candidatePool.forGroup(people.stream().map(Participant::taste).toList(), filters);
        if (pool.films().size() < MIN_CANDIDATES) throw new NotEnoughDataException(tooFew(filters));

        Map<Long, MovieFacts> byId = pool.films().stream().collect(Collectors.toMap(MovieFacts::tmdbId, Function.identity()));
        Set<String> names = people.stream().map(p -> p.name().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        MovieNightPick answer = gateway.generate(AiRequest.of(AiFeature.MOVIE_NIGHT, requesterId, buildContext(people, pool, request, filters), MovieNightPick.class)
                .validatedBy(a -> validate(a, byId.keySet(), names, people.size())));

        return new MovieNightResponse(
                film(byId, answer.pick().tmdbId(), answer.pick().reason()),
                answer.pitches(),
                answer.backups().stream().map(b -> film(byId, b.tmdbId(), b.reason())).toList());
    }

    // "Couldn't find enough unwatched Romance films in Chinese from 1990–2005 under 140 minutes. Try a
    // longer limit, a wider year range or a different mood." Names whichever filters were set, so
    // the hint says what to loosen.
    static String tooFew(NightFilters f) {
        String what = (f.includeWatched() ? "" : "unwatched ") + (f.mood().filters() ? f.mood().describe() : "films");
        String years = f.fromYear() != null && f.toYear() != null ? " from " + f.describeYears()
                : f.fromYear() != null ? " from " + f.fromYear() + " on"
                : f.toYear() != null ? " up to " + f.toYear() : "";
        String limit = f.maxRuntime() != null ? " under " + f.maxRuntime() + " minutes" : "";

        List<String> loosen = new ArrayList<>();
        if (f.maxRuntime() != null) loosen.add("a longer limit");
        if (f.hasYears()) loosen.add("a wider year range");
        if (f.mood().filters()) loosen.add("a different mood");
        String hint = loosen.isEmpty() ? "Try again later."
                : "Try " + (loosen.size() == 1 ? loosen.getFirst()
                : String.join(", ", loosen.subList(0, loosen.size() - 1)) + " or " + loosen.getLast()) + ".";
        return "Couldn't find enough " + what + years + limit + ". " + hint;
    }

    private List<Participant> participants(Set<Long> ids) {
        Map<Long, User> users = userRepository.findAllById(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));
        List<Participant> people = new ArrayList<>();
        for (Long id : ids) {
            User user = users.get(id);
            if (user == null) throw new ResourceNotFoundException("No member with id " + id);
            String name = user.getDisplayName() != null && !user.getDisplayName().isBlank() ? user.getDisplayName() : user.getUsername();
            UserTaste taste = loader.load(id);
            if (taste.size() < MIN_RANKED) {
                throw new NotEnoughDataException(name + " needs at least " + MIN_RANKED + " ranked films for a movie night pick.");
            }
            people.add(new Participant(name, taste));
        }
        return people;
    }

    String buildContext(List<Participant> people, CandidatePool.Pool pool, MovieNightRequest request, NightFilters filters) {
        Mood mood = filters.mood();
        Map<String, Object> constraints = new LinkedHashMap<>();
        constraints.put("group size", people.size());
        if (request.maxRuntime() != null) constraints.put("max runtime", request.maxRuntime() + " minutes (every candidate already fits)");
        if (filters.hasYears()) constraints.put("release years", filters.describeYears() + " (every candidate already fits)");
        if (filters.includeWatched()) {
            constraints.put("rewatches", "welcome. <already_seen> lists the candidates someone has logged and how they felt;"
                    + " say so in that person's pitch");
        }
        if (request.mood() != null && !request.mood().isBlank()) constraints.put("mood they asked for", PromptText.clean(request.mood(), 80));
        // Where the candidates came from, so the model weighs them the way the pool was built.
        switch (pool.source()) {
            case TASTE -> { }
            case MOOD_FAVOURITES -> constraints.put("candidates",
                    "mostly " + mood.describe() + " like ones the group liked ("
                            + pool.moodSeeds().stream().map(e -> PromptText.clean(e.title(), 80)).distinct().collect(Collectors.joining(", "))
                            + "); pick and backups must fit the mood");
            case MOOD_POPULAR -> constraints.put("candidates",
                    "nobody has liked " + mood.describe() + " yet, so these are the most popular ones, most popular first."
                            + " Prefer the better-known films; choose a less popular one only if it clearly suits the group better");
        }

        StringBuilder ctx = new StringBuilder(context.legend()).append(context.facts("constraints", constraints));
        for (Participant p : people) {
            // SHARED: their tags and watch facts, but not who they watched with or their reviews.
            String body = context.facts("their_stats", Map.of("most-used tags", TasteStats.list(TasteStats.entryTags(p.taste().entries()), 5)))
                    + context.rankedList("top_12", p.taste().top(12), EntryFormat.SHARED)
                    + context.rankedList("bottom_5", p.taste().bottom(5, 12), EntryFormat.SHARED);
            // The name is member-chosen text inside an attribute: clean it and drop quotes.
            ctx.append(context.section("participant name=\"" + PromptText.clean(p.name(), 50).replace("\"", "") + "\"", body));
        }
        ctx.append(context.candidates(pool.films()));
        if (filters.includeWatched()) ctx.append(alreadySeen(people, pool.films()));
        return ctx.toString();
    }

    // "tmdb:603 | The Matrix | Tim: liked it, 9.1/10": who in the group has logged each candidate.
    // Only the verdict and score: the same SHARED detail the participant sections give.
    private String alreadySeen(List<Participant> people, List<MovieFacts> films) {
        List<String> lines = new ArrayList<>();
        for (MovieFacts f : films) {
            List<String> who = new ArrayList<>();
            for (Participant p : people) {
                p.taste().find(f.tmdbId()).ifPresent(e -> who.add(PromptText.clean(p.name(), 50) + ": "
                        + PromptText.tierLabel(e.tier()) + ", " + PromptText.score(e.score()) + "/10"));
            }
            if (!who.isEmpty()) lines.add("tmdb:" + f.tmdbId() + " | " + PromptText.clean(f.title(), 120) + " | " + String.join("; ", who));
        }
        return lines.isEmpty() ? "" : context.section("already_seen", String.join("\n", lines));
    }

    static Optional<String> validate(MovieNightPick a, Set<Long> pool, Set<String> names, int groupSize) {
        return Grounding.first(
                () -> a.pick() == null ? Optional.of("pick was missing") : Optional.empty(),
                () -> Grounding.idsWithin("pick.tmdbId", List.of(a.pick().tmdbId()), pool, "<candidates>"),
                () -> Grounding.sizeBetween("backups", a.backups(), 2, 2),
                () -> Grounding.idsWithin("a backup tmdbId", a.backups().stream().map(MovieNightPick.Backup::tmdbId).toList(), pool, "<candidates>"),
                () -> Stream.concat(Stream.of(a.pick().tmdbId()), a.backups().stream().map(MovieNightPick.Backup::tmdbId)).distinct().count() == 3
                        ? Optional.empty() : Optional.of("the pick and the two backups were not three different films"),
                () -> Grounding.sizeBetween("pitches", a.pitches(), groupSize, groupSize),
                () -> a.pitches().stream()
                        .filter(p -> p.participantName() == null || !names.contains(p.participantName().strip().toLowerCase(Locale.ROOT)))
                        .findFirst()
                        .map(p -> "a pitch was for \"" + p.participantName() + "\", who is not one of the participants"));
    }

    private static MovieNightResponse.Film film(Map<Long, MovieFacts> pool, long tmdbId, String reason) {
        MovieFacts f = pool.get(tmdbId);
        return new MovieNightResponse.Film(f.tmdbId(), f.title(), f.releaseYear(), f.posterPath(), f.runtime(), reason);
    }
}
