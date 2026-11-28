package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;

import java.util.Optional;
import java.util.function.Function;

// Everything AiGateway needs for one model call.
//
//   context    the user message: the tagged text PromptContextBuilder produced
//   type       the record the answer must parse into
//   cacheKey   where to save the answer (null: never cached, e.g. the tiebreaker)
//   validator  the feature's grounding and sanity checks; returns a problem, or empty when the
//              answer is usable. The problem text goes back to the model on the retry.
public record AiRequest<T>(
        AiFeature feature,
        Long userId,
        String context,
        Class<T> type,
        String cacheKey,
        Function<T, Optional<String>> validator
) {
    public static <T> AiRequest<T> of(AiFeature feature, Long userId, String context, Class<T> type) {
        return new AiRequest<>(feature, userId, context, type, null, answer -> Optional.empty());
    }

    public AiRequest<T> cachedAs(String key) {
        return new AiRequest<>(feature, userId, context, type, key, validator);
    }

    public AiRequest<T> validatedBy(Function<T, Optional<String>> check) {
        return new AiRequest<>(feature, userId, context, type, cacheKey, check);
    }
}
