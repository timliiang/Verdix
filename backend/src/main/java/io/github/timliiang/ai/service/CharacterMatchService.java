package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.PromptContextBuilder.EntryFormat;
import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.TasteStats;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.context.WatchRow;
import io.github.timliiang.ai.dto.CharacterMatch;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.security.AuthService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// "Which film character are you?", picked from the member's own top 15.
//
// Minimum data: 5 ranked films. The character must come from their list, and fewer than 5 leaves
// the model choosing between almost no one.
//
// Cached once per member. The context is the top 15 plus habit stats over all their viewings, so a
// change to the top 15 regenerates it, and so does a new viewing that moves a habit percentage.
// Percentages are whole numbers, so small changes to a long history often leave the hash as it was.
@Service
@AllArgsConstructor
public class CharacterMatchService {

    static final int MIN_RANKED = 5;
    static final String CACHE_KEY = "all";

    private final AuthService authService;
    private final TasteDataLoader loader;
    private final PromptContextBuilder context;
    private final AiGateway gateway;

    public CharacterMatch match() {
        Long userId = authService.getCurrentUserId();
        UserTaste taste = loader.load(userId);
        if (taste.size() < MIN_RANKED) {
            throw new NotEnoughDataException("Rank at least " + MIN_RANKED + " films to get your character match. You have "
                    + taste.size() + " so far.");
        }

        List<RankedEntry> top = taste.top(15);
        List<WatchRow> watches = taste.watches();
        Map<String, Object> habits = new LinkedHashMap<>();
        habits.put("films ranked", taste.size());
        habits.put("viewings logged", watches.size());
        // "Noted", not "alone": a blank "watched with" may just mean they didn't fill it in.
        habits.put("viewings with company noted", TasteStats.share(TasteStats.count(watches, WatchRow::hasCompany), watches.size()));
        habits.put("rewatches", TasteStats.count(watches, WatchRow::isRewatch));
        habits.put("viewings in a theater", TasteStats.share(TasteStats.count(watches, w -> "theater".equals(w.platform())), watches.size()));
        habits.put("most-used platforms", TasteStats.list(TasteStats.platforms(watches), 3));
        habits.put("top genres in their top 15", TasteStats.list(TasteStats.genres(top), 4));
        habits.put("most-used tags", TasteStats.list(TasteStats.watchTags(watches), 5));

        String ctx = context.legend()
                + context.facts("viewing_habits", habits)
                + context.rankedList("ranked_list", top, EntryFormat.SNIPPET);

        Set<Long> sent = top.stream().map(RankedEntry::tmdbId).collect(Collectors.toSet());
        return gateway.generate(AiRequest.of(AiFeature.CHARACTER_MATCH, userId, ctx, CharacterMatch.class)
                .cachedAs(CACHE_KEY)
                .validatedBy(m -> Grounding.first(
                        () -> Grounding.notBlank("characterName", m.characterName()),
                        () -> Grounding.idsWithin("movieTmdbId", List.of(m.movieTmdbId()), sent, "<ranked_list>"),
                        () -> Grounding.sizeBetween("sharedTraits", m.sharedTraits(), 3, 3),
                        () -> m.runnerUp() == null ? java.util.Optional.of("runnerUp was missing") : java.util.Optional.empty(),
                        () -> Grounding.notBlank("runnerUp.characterName", m.runnerUp().characterName()),
                        () -> Grounding.idsWithin("runnerUp.movieTmdbId", List.of(m.runnerUp().movieTmdbId()), sent, "<ranked_list>"))));
    }
}
