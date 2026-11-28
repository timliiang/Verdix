package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.context.CrowdScore;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.PromptContextBuilder.EntryFormat;
import io.github.timliiang.ai.context.PromptText;
import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.TasteStats;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.context.WatchRow;
import io.github.timliiang.ai.dto.TasteRoast;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.security.AuthService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// "Verdix Wrapped": a playful roast of a month's or a year's watching.
//
// Which films count: those with a viewing in the period (by watch date, or by the day it was logged
// when no date was given). A film first seen years ago and rewatched this month counts this month.
//
// Minimum data: 5 films in the period. Fewer, and every "stat" is one film wearing a costume.
//
// Cached per period. The context includes every stat and film shown, so a new log in that period
// (or a re-rank of one of its films) changes the hash and the next request writes a fresh Wrapped.
@Service
@AllArgsConstructor
public class TasteRoastService {

    static final int MIN_FILMS = 5;

    private final AuthService authService;
    private final TasteDataLoader loader;
    private final PromptContextBuilder context;
    private final AiGateway gateway;

    public TasteRoast roast(String period) {
        RoastPeriod p = RoastPeriod.parse(period);
        Long userId = authService.getCurrentUserId();
        UserTaste taste = loader.load(userId);

        List<WatchRow> watches = taste.watches().stream().filter(w -> p.contains(w.effectiveDate())).toList();
        Set<Long> reviewIds = watches.stream().map(WatchRow::reviewId).collect(Collectors.toSet());
        // Still in ranked order, so "top" and "bottom" below mean their ranking, not log order.
        List<RankedEntry> films = taste.entries().stream().filter(e -> reviewIds.contains(e.reviewId())).toList();

        if (films.size() < MIN_FILMS) {
            throw new NotEnoughDataException("Log at least " + MIN_FILMS + " films in " + p.label()
                    + " for a Wrapped. You have " + films.size() + " so far.");
        }

        UserTaste slice = new UserTaste(userId, films, watches);
        String ctx = context.legend()
                + context.facts("stats", stats(p, slice, loader.crowdScores(films.stream().map(RankedEntry::movieId).toList(), userId)))
                + context.rankedList("top_films", slice.top(10), EntryFormat.SNIPPET)
                + context.rankedList("bottom_films", slice.bottom(5, 10), EntryFormat.SNIPPET);

        return gateway.generate(AiRequest.of(AiFeature.TASTE_ROAST, userId, ctx, TasteRoast.class)
                .cachedAs(p.key())
                .validatedBy(r -> Grounding.first(
                        () -> Grounding.sizeBetween("slides", r.slides(), 5, 7),
                        () -> r.slides().stream()
                                .map(s -> Grounding.first(
                                        () -> Grounding.notBlank("a slide headline", s.headline()),
                                        () -> Grounding.notBlank("a slide body", s.body()),
                                        () -> Grounding.notBlank("a slide's referencedStat", s.referencedStat())))
                                .flatMap(java.util.Optional::stream).findFirst(),
                        () -> Grounding.notBlank("personaTitle", r.personaTitle()))));
    }

    // Every number the slides may quote, worked out here. Package-private for the tests.
    Map<String, Object> stats(RoastPeriod p, UserTaste slice, Map<Long, CrowdScore> crowd) {
        List<RankedEntry> films = slice.entries();
        List<WatchRow> watches = slice.watches();
        long n = films.size();

        Map<String, Object> s = new LinkedHashMap<>();
        s.put("period", p.label());
        s.put("films logged", n);
        s.put("viewings logged (rewatches included)", watches.size());
        s.put("average score", PromptText.score(TasteStats.average(films)));

        List<TasteStats.Count> genres = TasteStats.genres(films);
        if (!genres.isEmpty()) {
            TasteStats.Count top = genres.getFirst();
            s.put("top genre", top.label() + ": " + TasteStats.share(top.count(), n) + " of films");
            s.put("other big genres", TasteStats.list(genres.subList(1, genres.size()), 3));
        }
        s.put("films per tier", tierCounts(films));
        TasteStats.topCompanion(watches).ifPresent(c ->
                s.put("top companion", c.label() + ": " + TasteStats.share(c.count(), watches.size()) + " of viewings"));
        s.put("viewings with company noted", TasteStats.share(TasteStats.count(watches, WatchRow::hasCompany), watches.size()));
        s.put("top tags", TasteStats.list(TasteStats.watchTags(watches), 5));
        s.put("rewatches", TasteStats.count(watches, WatchRow::isRewatch));
        s.put("viewings in a theater", TasteStats.share(TasteStats.count(watches, w -> "theater".equals(w.platform())), watches.size()));
        s.put("most-used platforms", TasteStats.list(TasteStats.platforms(watches), 3));
        s.put("biggest gap vs other members", biggestGap(films, crowd));
        return s;
    }

    private static String tierCounts(List<RankedEntry> films) {
        Map<String, Long> byTier = films.stream().collect(Collectors.groupingBy(
                e -> PromptText.tierLabel(e.tier()), LinkedHashMap::new, Collectors.counting()));
        return byTier.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
    }

    // The film where they disagree most with everyone else who reviewed it, either direction.
    // Null (and so left out of the prompt) when no film in the period has another reviewer.
    private static String biggestGap(List<RankedEntry> films, Map<Long, CrowdScore> crowd) {
        return films.stream()
                .filter(e -> crowd.containsKey(e.movieId()))
                .max(Comparator.comparingDouble((RankedEntry e) -> Math.abs(e.score() - crowd.get(e.movieId()).average()))
                        .thenComparing(RankedEntry::rank, Comparator.reverseOrder()))
                .map(e -> {
                    CrowdScore c = crowd.get(e.movieId());
                    double gap = e.score() - c.average();
                    return e.title() + ": you " + PromptText.score(e.score()) + ", other members average "
                            + PromptText.score(c.average()) + " over " + c.count() + (c.count() == 1 ? " review" : " reviews")
                            + " (" + (gap >= 0 ? "+" : "") + PromptText.score(gap) + ")";
                })
                .orElse(null);
    }
}
