package io.github.timliiang.ai.service;

import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.config.AiProvider;
import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.AiUnavailableException;
import io.github.timliiang.ai.prompt.PromptLoader;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

import java.util.Optional;

// The one path every AI call takes. Feature services build a context and a validator; this does the
// rest, in this order:
//
//   1. cache     same member, feature, key and context hash -> return the saved answer, free
//   2. limit     take one call from the member's allowance (only real calls count)
//   3. call      system prompt + context -> the vendor, answer parsed into the feature's record
//   4. validate  the feature's grounding checks
//   5. retry     once, if 3 gave unparseable JSON or 4 found a problem, telling the model what was
//                wrong; a second failure is a clean 502, never the raw answer
//   6. save      only validated answers are cached
//
// Errors are sorted by whose fault they are. A JacksonException means the model answered but not in
// the requested shape: worth one retry. Any other exception from the call means the vendor didn't
// answer properly (timeout, outage, bad key, refusal at the HTTP level): retrying here would just
// double the wait, and the vendor SDK has already retried transient network errors. That becomes 503.
@Slf4j
@Component
@AllArgsConstructor
public class AiGateway {

    static final int MAX_ATTEMPTS = 2;

    private final AiProvider provider;
    private final PromptLoader prompts;
    private final AiResultCache cache;
    private final AiRateLimiter rateLimiter;

    public <T> T generate(AiRequest<T> request) {
        String system = prompts.systemPrompt(request.feature());
        String contextHash = AiResultCache.hash(provider.identity(), system, request.context(), request.type().getName());

        if (request.cacheKey() != null) {
            Optional<T> saved = cache.find(request.userId(), request.feature(), request.cacheKey(), contextHash, request.type());
            if (saved.isPresent()) return saved.get();
        }

        rateLimiter.acquire(request.userId());
        T answer = callUntilValid(system, request);

        if (request.cacheKey() != null) {
            cache.save(request.userId(), request.feature(), request.cacheKey(), contextHash, answer);
        }
        return answer;
    }

    private <T> T callUntilValid(String system, AiRequest<T> request) {
        String problem = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            Optional<T> answer = callOnce(system, withCorrection(request.context(), problem), request);
            problem = answer.isEmpty()
                    ? "it was not valid JSON matching the requested schema"
                    : request.validator().apply(answer.get()).orElse(null);
            if (problem == null) return answer.get();
            // The problem, never the raw answer: model output may quote member reviews.
            log.warn("AI {} attempt {} rejected: {}", request.feature(), attempt, problem);
        }
        throw new AiOutputException("We couldn't get a usable answer this time. Try again in a moment.");
    }

    // On the retry, the same context plus a note saying what was wrong. The note is our own text
    // (from Grounding), never the model's previous answer, so nothing unvalidated is fed back in.
    private static String withCorrection(String context, String problem) {
        if (problem == null) return context;
        return context + "\n<correction>Your previous answer was rejected because " + problem
                + ". Answer again, following the schema and using only what is in the context above.</correction>\n";
    }

    private <T> Optional<T> callOnce(String system, String userMessage, AiRequest<T> request) {
        ChatClient client = provider.client();   // AiUnavailableException when no vendor is set up
        try {
            T answer = client.prompt()
                    .system(system)
                    .user(userMessage)
                    .options(provider.optionsFor(request.feature()))
                    .call()
                    // Native structured output: the record's JSON schema goes to the vendor as an API
                    // constraint (for Claude, output_config.format), so the reply is JSON of that
                    // shape rather than prose we hope contains JSON.
                    .entity(request.type(), spec -> {
                        if (provider.nativeStructuredOutput()) spec.useProviderStructuredOutput();
                    });
            return Optional.ofNullable(answer);
        } catch (JacksonException e) {
            return Optional.empty();
        } catch (RuntimeException e) {
            log.warn("AI {} call to {} failed: {}", request.feature(), provider.identity(), e.toString());
            throw new AiUnavailableException("The AI is unavailable right now. Try again shortly.", e);
        }
    }
}
