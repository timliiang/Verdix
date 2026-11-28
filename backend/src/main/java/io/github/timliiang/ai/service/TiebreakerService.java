package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.PromptContextBuilder.EntryFormat;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.TasteStats;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.dto.Tiebreaker;
import io.github.timliiang.ai.dto.TiebreakerRequest;
import io.github.timliiang.ai.dto.TiebreakerResponse;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.security.AuthService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

// "I can't decide": one sharp question to help pick between two films mid-ranking.
//
// Minimum data: 1 ranked film. A head-to-head only happens against a film already on the list, so
// a member with none can't be stuck in one.
//
// Not cached: it's asked at a moment of indecision about one specific pair, and a fresh question
// each time is part of the point.
@Slf4j
@Service
@AllArgsConstructor
public class TiebreakerService {

    static final int MIN_RANKED = 1;

    private final AuthService authService;
    private final TasteDataLoader loader;
    private final PromptContextBuilder context;
    private final MovieService movieService;
    private final AiGateway gateway;

    public TiebreakerResponse ask(TiebreakerRequest request) {
        if (request.movieAId().equals(request.movieBId())) {
            throw new BadRequestException("Pick two different films.");
        }
        Long userId = authService.getCurrentUserId();
        UserTaste taste = loader.load(userId);
        if (taste.size() < MIN_RANKED) {
            throw new NotEnoughDataException("Rank a film first; then there's something to compare against.");
        }

        Map<String, Object> habits = new LinkedHashMap<>();
        habits.put("films ranked", taste.size());
        habits.put("most-used tags", TasteStats.list(TasteStats.entryTags(taste.entries()), 6));

        String ctx = context.legend()
                + context.film("movie_a", movieService.getFacts(request.movieAId()), taste.find(request.movieAId()).orElse(null))
                + context.film("movie_b", movieService.getFacts(request.movieBId()), taste.find(request.movieBId()).orElse(null))
                + context.facts("their_taste", habits)
                + context.rankedList("top_10", taste.top(10), EntryFormat.COMPACT);

        Tiebreaker answer = gateway.generate(AiRequest.of(AiFeature.TIEBREAKER, userId, ctx, Tiebreaker.class)
                .validatedBy(t -> Grounding.notBlank("question", t.question())));

        // Logged, not returned: which differences the model goes for (rewatchability? a scene?)
        // is useful for tuning the prompt, and meaningless to the member.
        log.info("Tiebreaker {} vs {} targeted: {}", request.movieAId(), request.movieBId(), answer.differenceTargeted());
        String followUp = answer.followUp() == null || answer.followUp().isBlank() ? null : answer.followUp();
        return new TiebreakerResponse(answer.question(), followUp);
    }
}
