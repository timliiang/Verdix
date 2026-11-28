package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.AiTestSupport.FakeChat;
import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.config.UnconfiguredProvider;
import io.github.timliiang.ai.dto.Tiebreaker;
import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.AiRateLimitedException;
import io.github.timliiang.ai.exception.AiUnavailableException;
import io.github.timliiang.ai.prompt.PromptLoader;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.core.exc.StreamReadException;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// The rules every feature shares, tested once here: cache, rate limit, retry, error mapping.
class AiGatewayTest {

    private final FakeChat chat = new FakeChat();
    private final AiResultCache cache = mock(AiResultCache.class);
    private final AiRateLimiter limiter = mock(AiRateLimiter.class);
    private final AiGateway gateway = chat.gateway(cache, limiter);

    private static final Tiebreaker GOOD = new Tiebreaker("Which would you rewatch tonight?", "", "rewatchability");
    private static final Tiebreaker BLANK = new Tiebreaker(" ", "", "");

    private static AiRequest<Tiebreaker> request() {
        return AiRequest.of(AiFeature.TIEBREAKER, 7L, "<context/>", Tiebreaker.class)
                .validatedBy(t -> Grounding.notBlank("question", t.question()));
    }

    @Test
    void validAnswer_isReturned_afterOneCall() {
        chat.answers(Tiebreaker.class, GOOD);

        assertThat(gateway.generate(request())).isEqualTo(GOOD);
        assertThat(chat.calls()).isEqualTo(1);
        verify(limiter).acquire(7L);
        verify(chat.spec).system(contains("You are the AI inside Verdix"));
        verify(chat.spec).system(contains("ONE sharp, specific question"));
    }

    @Test
    void rejectedAnswer_isRetriedOnce_withTheProblemSpelledOut() {
        chat.answers(Tiebreaker.class, BLANK, GOOD);

        assertThat(gateway.generate(request())).isEqualTo(GOOD);
        assertThat(chat.calls()).isEqualTo(2);
        assertThat(chat.userMessages().get(0)).doesNotContain("<correction>");
        assertThat(chat.userMessages().get(1)).startsWith("<context/>").contains("<correction>").contains("question was empty");
        // Retries share one rate-limit slot: the member asked once.
        verify(limiter, times(1)).acquire(7L);
    }

    @Test
    void twoRejectedAnswers_becomeACleanError_neverTheRawAnswer() {
        chat.answers(Tiebreaker.class, BLANK, BLANK, GOOD);

        assertThatThrownBy(() -> gateway.generate(request().cachedAs("k")))
                .isInstanceOf(AiOutputException.class)
                .hasMessageNotContaining("rewatch");
        assertThat(chat.calls()).isEqualTo(2);
        verify(cache, never()).save(any(), any(), any(), any(), any());
    }

    @Test
    void unparseableJson_countsAsARejectedAttempt() {
        when(chat.call.entity(eq(Tiebreaker.class), any(java.util.function.Consumer.class)))
                .thenThrow(new StreamReadException(null, "Unexpected character"))
                .thenReturn(GOOD);

        assertThat(gateway.generate(request())).isEqualTo(GOOD);
        assertThat(chat.userMessages().get(1)).contains("not valid JSON");
    }

    @Test
    void vendorFailure_is503_withoutARetry() {
        chat.fails(Tiebreaker.class, new RuntimeException("connect timed out: api.anthropic.com"));

        assertThatThrownBy(() -> gateway.generate(request()))
                .isInstanceOf(AiUnavailableException.class)
                .hasMessageNotContaining("anthropic");
        assertThat(chat.calls()).isEqualTo(1);
    }

    @Test
    void noVendorConfigured_is503() {
        AiGateway unconfigured = new AiGateway(new UnconfiguredProvider(),
                new PromptLoader(new DefaultResourceLoader()), cache, limiter);

        assertThatThrownBy(() -> unconfigured.generate(request())).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void cacheHit_skipsTheModelAndTheRateLimit() {
        when(cache.find(eq(7L), eq(AiFeature.TIEBREAKER), eq("k"), anyString(), eq(Tiebreaker.class)))
                .thenReturn(Optional.of(GOOD));

        assertThat(gateway.generate(request().cachedAs("k"))).isEqualTo(GOOD);
        assertThat(chat.calls()).isZero();
        verifyNoInteractions(limiter);
    }

    @Test
    void cacheMiss_savesTheValidatedAnswer_underTheContextHash() {
        when(cache.find(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        chat.answers(Tiebreaker.class, GOOD);

        gateway.generate(request().cachedAs("k"));

        String expectedHash = AiResultCache.hash("anthropic/test-model",
                new PromptLoader(new DefaultResourceLoader()).systemPrompt(AiFeature.TIEBREAKER),
                "<context/>", Tiebreaker.class.getName());
        verify(cache).find(7L, AiFeature.TIEBREAKER, "k", expectedHash, Tiebreaker.class);
        verify(cache).save(7L, AiFeature.TIEBREAKER, "k", expectedHash, GOOD);
    }

    @Test
    void differentContext_hashesDifferently() {
        assertThat(AiResultCache.hash("a", "context 1")).isNotEqualTo(AiResultCache.hash("a", "context 2"));
        assertThat(AiResultCache.hash("ab", "c")).isNotEqualTo(AiResultCache.hash("a", "bc"));
        assertThat(AiResultCache.hash("x")).hasSize(64).isEqualTo(AiResultCache.hash("x"));
    }

    @Test
    void rateLimited_stopsBeforeTheModel() {
        doThrow(new AiRateLimitedException(Duration.ofMinutes(5))).when(limiter).acquire(7L);

        assertThatThrownBy(() -> gateway.generate(request())).isInstanceOf(AiRateLimitedException.class);
        assertThat(chat.calls()).isZero();
    }
}
