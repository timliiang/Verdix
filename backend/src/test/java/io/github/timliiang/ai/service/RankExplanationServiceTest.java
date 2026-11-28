package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.AiTestSupport;
import io.github.timliiang.ai.AiTestSupport.FakeChat;
import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.dto.RankExplanation;
import io.github.timliiang.ai.dto.RankExplanation.Confidence;
import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import io.github.timliiang.common.exception.ResourceNotFoundException;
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

class RankExplanationServiceTest {

    private final FakeChat chat = new FakeChat();
    private final AuthService auth = mock(AuthService.class);
    private final TasteDataLoader loader = mock(TasteDataLoader.class);
    private final AiResultCache cache = mock(AiResultCache.class);
    private final RankExplanationService service = new RankExplanationService(auth, loader, new PromptContextBuilder(),
            chat.gateway(cache, mock(AiRateLimiter.class)));

    private static final RankExplanation GOOD = new RankExplanation("You seem to prize slow burns.",
            List.of(new RankExplanation.Reason("It edges out Film 7", "ranked just above Film 7")), "", Confidence.MEDIUM);

    @BeforeEach
    void setUp() {
        when(auth.getCurrentUserId()).thenReturn(7L);
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 20, LocalDate.of(2026, 10, 1)));
        when(cache.find(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void sendsTheFilm_itsTwoNeighboursEachSide_andTheTop15() {
        chat.answers(RankExplanation.class, GOOD);

        service.explain(1006L);   // Film 6

        String context = chat.userMessages().getFirst();
        assertThat(context).contains("overall rank: #6 of 20")
                .contains("rank in its tier: #6 of 10 films where they liked it")
                .contains("<target>\n#6 | tmdb:1006")
                .contains("<ranked_just_above>\n#4 | tmdb:1004").contains("#5 | tmdb:1005")
                .contains("<ranked_just_below>\n#7 | tmdb:1007").contains("#8 | tmdb:1008")
                .contains("<review>Review of film 6</review>");
        // Top 15 is compact: no reviews or watch facts for those lines.
        String top15 = context.substring(context.indexOf("<top_15>"));
        assertThat(top15).contains("#15 | tmdb:1015").doesNotContain("#16 |").doesNotContain("<review>");
        verify(cache).save(eq(7L), eq(AiFeature.RANK_EXPLANATION), eq("1006"), anyString(), eq(GOOD));
    }

    @Test
    void unrankedFilm_is404_beforeAnyModelCall() {
        assertThatThrownBy(() -> service.explain(424242L)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void tooFewFilms_isNotEnoughData() {
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 2, LocalDate.of(2026, 10, 1)));

        assertThatThrownBy(() -> service.explain(1001L)).isInstanceOf(NotEnoughDataException.class);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void cacheHit_skipsTheModel() {
        when(cache.find(eq(7L), eq(AiFeature.RANK_EXPLANATION), eq("1006"), anyString(), eq(RankExplanation.class)))
                .thenReturn(Optional.of(GOOD));

        assertThat(service.explain(1006L)).isSameAs(GOOD);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void reRanking_changesTheContext_soTheOldAnswerIsNotReused() {
        chat.answers(RankExplanation.class, GOOD, GOOD);
        service.explain(1006L);
        // Same film, but now the list has a 21st film: the "#6 of 20" fact changes.
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 21, LocalDate.of(2026, 10, 1)));
        service.explain(1006L);

        var hashes = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(cache, times(2)).find(eq(7L), eq(AiFeature.RANK_EXPLANATION), eq("1006"), hashes.capture(), any());
        assertThat(hashes.getAllValues().get(0)).isNotEqualTo(hashes.getAllValues().get(1));
    }

    @Test
    void missingConfidenceTwice_isAnOutputError_andNothingIsCached() {
        RankExplanation noConfidence = new RankExplanation("s", GOOD.reasons(), "", null);
        chat.answers(RankExplanation.class, noConfidence, noConfidence);

        assertThatThrownBy(() -> service.explain(1006L)).isInstanceOf(AiOutputException.class);
        assertThat(chat.calls()).isEqualTo(2);
        verify(cache, never()).save(any(), any(), any(), any(), any());
    }
}
