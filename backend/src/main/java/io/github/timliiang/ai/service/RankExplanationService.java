package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.PromptContextBuilder.EntryFormat;
import io.github.timliiang.ai.context.PromptText;
import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.dto.RankExplanation;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.security.AuthService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

// "Why is this film at #7?": reasons drawn from the film's neighbours, tags and review.
//
// Minimum data: 3 ranked films. A position only means something relative to other films; with one
// or two there are no neighbours to compare against.
//
// Comparison history (which head-to-heads it won or lost) isn't stored, so the evidence is the
// neighbours instead: the films just above it are, in effect, the ones it lost to.
//
// Cached per film. The context holds the film's rank out of the total, its neighbours and the top
// 15, so re-ranking it, or adding or removing any film, changes the hash: that is the
// "invalidated when the ranking changes" rule, with no extra code.
@Service
@AllArgsConstructor
public class RankExplanationService {

    static final int MIN_RANKED = 3;

    private final AuthService authService;
    private final TasteDataLoader loader;
    private final PromptContextBuilder context;
    private final AiGateway gateway;

    public RankExplanation explain(Long tmdbId) {
        Long userId = authService.getCurrentUserId();
        UserTaste taste = loader.load(userId);
        RankedEntry target = taste.find(tmdbId)
                .orElseThrow(() -> new ResourceNotFoundException("You haven't ranked that film."));
        if (taste.size() < MIN_RANKED) {
            throw new NotEnoughDataException("Rank at least " + MIN_RANKED
                    + " films, so there's something to compare this one against.");
        }

        long inTier = taste.entries().stream().filter(e -> e.tier() == target.tier()).count();
        long tierRank = taste.entries().stream().filter(e -> e.tier() == target.tier() && e.rank() <= target.rank()).count();
        Map<String, Object> position = new LinkedHashMap<>();
        position.put("film", target.title());
        position.put("overall rank", "#" + target.rank() + " of " + taste.size());
        position.put("rank in its tier", "#" + tierRank + " of " + inTier + " films where they " + PromptText.tierLabel(target.tier()));
        position.put("score", PromptText.score(target.score()) + "/10");

        String ctx = context.legend()
                + context.facts("position", position)
                + context.rankedList("target", java.util.List.of(target), EntryFormat.FULL)
                + context.rankedList("ranked_just_above", taste.above(target, 2), EntryFormat.FULL)
                + context.rankedList("ranked_just_below", taste.below(target, 2), EntryFormat.FULL)
                + context.rankedList("top_15", taste.top(15), EntryFormat.COMPACT);

        return gateway.generate(AiRequest.of(AiFeature.RANK_EXPLANATION, userId, ctx, RankExplanation.class)
                .cachedAs(String.valueOf(tmdbId))
                .validatedBy(r -> Grounding.first(
                        () -> Grounding.notBlank("summary", r.summary()),
                        () -> Grounding.sizeBetween("reasons", r.reasons(), 1, 4),
                        () -> r.confidence() == null ? java.util.Optional.of("confidence was missing") : java.util.Optional.empty())));
    }
}
