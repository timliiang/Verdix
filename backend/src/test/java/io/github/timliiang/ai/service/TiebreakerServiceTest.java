package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiTestSupport;
import io.github.timliiang.ai.AiTestSupport.FakeChat;
import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.dto.Tiebreaker;
import io.github.timliiang.ai.dto.TiebreakerRequest;
import io.github.timliiang.ai.dto.TiebreakerResponse;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.security.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TiebreakerServiceTest {

    private final FakeChat chat = new FakeChat();
    private final AuthService auth = mock(AuthService.class);
    private final TasteDataLoader loader = mock(TasteDataLoader.class);
    private final MovieService movies = mock(MovieService.class);
    private final AiResultCache cache = mock(AiResultCache.class);
    private final TiebreakerService service = new TiebreakerService(auth, loader, new PromptContextBuilder(), movies,
            chat.gateway(cache, mock(AiRateLimiter.class)));

    // Film 1 (tmdb 1001) is on the list; 9999 is the new film being ranked.
    private static final TiebreakerRequest PAIR = new TiebreakerRequest(9999L, 1001L);

    @BeforeEach
    void setUp() {
        when(auth.getCurrentUserId()).thenReturn(7L);
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 4, LocalDate.of(2026, 10, 1)));
        when(movies.getFacts(9999L)).thenReturn(new MovieFacts(9999L, "Heat", 1995, List.of("Crime"), 170, "Cops and robbers.", "/h.jpg", "en"));
        when(movies.getFacts(1001L)).thenReturn(new MovieFacts(1001L, "Film 1", 2001, List.of("Drama"), 120, "A drama.", "/1.jpg", "en"));
    }

    @Test
    void returnsTheQuestion_andKeepsDifferenceTargetedServerSide() {
        chat.answers(Tiebreaker.class, new Tiebreaker("Which ending stays with you?", "No pressure.", "endings"));

        TiebreakerResponse response = service.ask(PAIR);

        assertThat(response).isEqualTo(new TiebreakerResponse("Which ending stays with you?", "No pressure."));
        String context = chat.userMessages().getFirst();
        assertThat(context).contains("<movie_a>\ntmdb:9999 | Heat (1995) | Crime | 170 min | Cops and robbers.")
                .contains("not on their list yet")
                .contains("<movie_b>").contains("their entry: #1 | tmdb:1001")
                .contains("<top_10>");
    }

    @Test
    void blankFollowUp_becomesNull() {
        chat.answers(Tiebreaker.class, new Tiebreaker("Which one?", "  ", "x"));

        assertThat(service.ask(PAIR).followUp()).isNull();
    }

    @Test
    void blankQuestion_isRetriedOnce() {
        chat.answers(Tiebreaker.class, new Tiebreaker("", "", "x"), new Tiebreaker("Which one?", "", "x"));

        assertThat(service.ask(PAIR).question()).isEqualTo("Which one?");
        assertThat(chat.calls()).isEqualTo(2);
    }

    @Test
    void sameFilmTwice_isABadRequest() {
        assertThatThrownBy(() -> service.ask(new TiebreakerRequest(5L, 5L))).isInstanceOf(BadRequestException.class);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void emptyList_isNotEnoughData_andNeverCallsTheModel() {
        when(loader.load(7L)).thenReturn(new UserTaste(7L, List.of(), List.of()));

        assertThatThrownBy(() -> service.ask(PAIR)).isInstanceOf(NotEnoughDataException.class);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void neverCached() {
        chat.answers(Tiebreaker.class, new Tiebreaker("Which one?", "", "x"));

        service.ask(PAIR);

        verifyNoInteractions(cache);
    }
}
