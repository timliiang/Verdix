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
import java.util.HashSet;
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
// the pool is seeded from their top 3.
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

        Set<Long> logged = new HashSet<>();
        List<Long> seeds = new ArrayList<>();
        for (Participant p : people) {
            logged.addAll(p.taste().tmdbIds());
            p.taste().top(CandidatePool.SEEDS_PER_PERSON).forEach(e -> seeds.add(e.tmdbId()));
        }
        List<MovieFacts> pool = candidatePool.build(seeds, logged, request.maxRuntime());
        if (pool.size() < MIN_CANDIDATES) {
            throw new NotEnoughDataException(request.maxRuntime() != null
                    ? "Couldn't find enough unwatched films under " + request.maxRuntime() + " minutes. Try a longer limit."
                    : "Couldn't find enough films nobody has seen yet. Try again later.");
        }

        Map<Long, MovieFacts> byId = pool.stream().collect(Collectors.toMap(MovieFacts::tmdbId, Function.identity()));
        Set<String> names = people.stream().map(p -> p.name().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        MovieNightPick answer = gateway.generate(AiRequest.of(AiFeature.MOVIE_NIGHT, requesterId, buildContext(people, pool, request), MovieNightPick.class)
                .validatedBy(a -> validate(a, byId.keySet(), names, people.size())));

        return new MovieNightResponse(
                film(byId, answer.pick().tmdbId(), answer.pick().reason()),
                answer.pitches(),
                answer.backups().stream().map(b -> film(byId, b.tmdbId(), b.reason())).toList());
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

    String buildContext(List<Participant> people, List<MovieFacts> pool, MovieNightRequest request) {
        Map<String, Object> constraints = new LinkedHashMap<>();
        constraints.put("group size", people.size());
        if (request.maxRuntime() != null) constraints.put("max runtime", request.maxRuntime() + " minutes (every candidate already fits)");
        if (request.mood() != null && !request.mood().isBlank()) constraints.put("mood they asked for", PromptText.clean(request.mood(), 80));

        StringBuilder ctx = new StringBuilder(context.legend()).append(context.facts("constraints", constraints));
        for (Participant p : people) {
            // SHARED: their tags and watch facts, but not who they watched with or their reviews.
            String body = context.facts("their_stats", Map.of("most-used tags", TasteStats.list(TasteStats.entryTags(p.taste().entries()), 5)))
                    + context.rankedList("top_12", p.taste().top(12), EntryFormat.SHARED)
                    + context.rankedList("bottom_5", p.taste().bottom(5, 12), EntryFormat.SHARED);
            // The name is member-chosen text inside an attribute: clean it and drop quotes.
            ctx.append(context.section("participant name=\"" + PromptText.clean(p.name(), 50).replace("\"", "") + "\"", body));
        }
        return ctx.append(context.candidates(pool)).toString();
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
