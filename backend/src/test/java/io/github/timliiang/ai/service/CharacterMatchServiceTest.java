package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.AiTestSupport;
import io.github.timliiang.ai.AiTestSupport.FakeChat;
import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.dto.CharacterMatch;
import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import io.github.timliiang.security.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CharacterMatchServiceTest {

    private final FakeChat chat = new FakeChat();
    private final AuthService auth = mock(AuthService.class);
    private final TasteDataLoader loader = mock(TasteDataLoader.class);
    private final AiResultCache cache = mock(AiResultCache.class);
    private final CharacterMatchService service = new CharacterMatchService(auth, loader, new PromptContextBuilder(),
            chat.gateway(cache, mock(AiRateLimiter.class)));

    private static final List<CharacterMatch.Trait> TRAITS = List.of(
            new CharacterMatch.Trait("Patient", "slow burn ×2"),
            new CharacterMatch.Trait("Loyal", "Sam: 2 of 8"),
            new CharacterMatch.Trait("Big-screen purist", "4 of 8 in a theater"));

    private static CharacterMatch match(long movieId, long runnerUpMovieId) {
        return new CharacterMatch("Neil McCauley", movieId, "Disciplined to a fault.", TRAITS,
                new CharacterMatch.RunnerUp("Vincent Hanna", runnerUpMovieId, "Same film, other side."));
    }

    @BeforeEach
    void setUp() {
        when(auth.getCurrentUserId()).thenReturn(7L);
        // 20 films: the top 15 (tmdb 1001-1015) are sent; 1016-1020 are not.
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 20, LocalDate.of(2026, 10, 1)));
        when(cache.find(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void groundedAnswer_isReturnedAndCached() {
        CharacterMatch good = match(1003L, 1012L);
        chat.answers(CharacterMatch.class, good);

        assertThat(service.match()).isEqualTo(good);
        String context = chat.userMessages().getFirst();
        assertThat(context).contains("<viewing_habits>").contains("viewings with company noted: 5 of 20 (25%)")
                .contains("<ranked_list>").contains("#15 | tmdb:1015").doesNotContain("tmdb:1016");
        verify(cache).save(eq(7L), eq(AiFeature.CHARACTER_MATCH), eq("all"), anyString(), eq(good));
    }

    @Test
    void characterFromAFilmNotSent_isRetried() {
        // 1018 is on their list, but outside the top 15 that was sent: not grounded.
        chat.answers(CharacterMatch.class, match(1018L, 1002L), match(1003L, 1002L));

        assertThat(service.match().movieTmdbId()).isEqualTo(1003L);
        assertThat(chat.userMessages().get(1))
                .contains("movieTmdbId was 1018, which is not a tmdb id from <ranked_list>");
    }

    @Test
    void ungroundedRunnerUpTwice_isAnOutputError() {
        chat.answers(CharacterMatch.class, match(1003L, 603L), match(1003L, 603L));

        assertThatThrownBy(service::match).isInstanceOf(AiOutputException.class);
        verify(cache, never()).save(any(), any(), any(), any(), any());
    }

    @Test
    void tooFewFilms_isNotEnoughData() {
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 4, LocalDate.of(2026, 10, 1)));

        assertThatThrownBy(service::match).isInstanceOf(NotEnoughDataException.class).hasMessageContaining("4 so far");
        assertThat(chat.calls()).isZero();
    }

    @Test
    void cacheHit_skipsTheModel() {
        CharacterMatch saved = match(1001L, 1002L);
        when(cache.find(eq(7L), eq(AiFeature.CHARACTER_MATCH), eq("all"), anyString(), eq(CharacterMatch.class)))
                .thenReturn(Optional.of(saved));

        assertThat(service.match()).isSameAs(saved);
        assertThat(chat.calls()).isZero();
    }
}
