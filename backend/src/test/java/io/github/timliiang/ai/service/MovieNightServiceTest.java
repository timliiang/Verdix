package io.github.timliiang.ai.service;

import io.github.timliiang.ai.AiTestSupport;
import io.github.timliiang.ai.AiTestSupport.FakeChat;
import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.context.PromptContextBuilder;
import io.github.timliiang.ai.context.TasteDataLoader;
import io.github.timliiang.ai.dto.MovieNightPick;
import io.github.timliiang.ai.dto.MovieNightRequest;
import io.github.timliiang.ai.dto.MovieNightResponse;
import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import io.github.timliiang.movie.MovieFacts;
import io.github.timliiang.security.AuthService;
import io.github.timliiang.user.SelfOnlyUserVisibilityService;
import io.github.timliiang.user.User;
import io.github.timliiang.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MovieNightServiceTest {

    private final FakeChat chat = new FakeChat();
    private final AuthService auth = mock(AuthService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final TasteDataLoader loader = mock(TasteDataLoader.class);
    private final CandidatePool pool = mock(CandidatePool.class);
    private final AiResultCache cache = mock(AiResultCache.class);
    private final MovieNightService service = new MovieNightService(auth, new SelfOnlyUserVisibilityService(), users,
            loader, new PromptContextBuilder(), pool, chat.gateway(cache, mock(AiRateLimiter.class)));

    // Candidates tmdb 1..5, none on the member's list (theirs are 1001+).
    private static final List<MovieFacts> CANDIDATES = LongStream.rangeClosed(1, 5)
            .mapToObj(id -> new MovieFacts(id, "Candidate " + id, 2010, List.of("Thriller"), 100, "Plot " + id, "/c" + id + ".jpg", "en"))
            .toList();

    private static MovieNightPick answer(long pick, long backup1, long backup2, String name) {
        return new MovieNightPick(new MovieNightPick.Pick(pick, "Fits everyone"),
                List.of(new MovieNightPick.PersonPitch(name, "Like Film 1, but tighter.", "")),
                List.of(new MovieNightPick.Backup(backup1, "Also good"), new MovieNightPick.Backup(backup2, "Also fine")));
    }

    @BeforeEach
    void setUp() {
        when(auth.getCurrentUserId()).thenReturn(7L);
        User me = new User();
        me.setId(7L);
        me.setUsername("tim");
        me.setDisplayName("Tim");
        when(users.findAllById(any())).thenReturn(List.of(me));
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 15, LocalDate.of(2026, 10, 1)));
        when(pool.forGroup(anyList(), any())).thenReturn(pool(CANDIDATES));
    }

    private static CandidatePool.Pool pool(List<MovieFacts> films) {
        return new CandidatePool.Pool(films, CandidatePool.Source.TASTE, List.of());
    }

    @Test
    void anyoneElse_isRefused_beforeTheirDataIsRead() {
        assertThatThrownBy(() -> service.pick(new MovieNightRequest(List.of(8L), null, null, null, null, null)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(loader, pool);
        assertThat(chat.calls()).isZero();
    }

    @Test
    void groundedPick_isEnrichedFromTheCatalogue() {
        chat.answers(MovieNightPick.class, answer(3, 1, 5, "Tim"));

        MovieNightResponse response = service.pick(new MovieNightRequest(null, 120, "something tense", null, null, null));

        assertThat(response.pick()).isEqualTo(new MovieNightResponse.Film(3L, "Candidate 3", 2010, "/c3.jpg", 100, "Fits everyone"));
        assertThat(response.backups()).extracting(MovieNightResponse.Film::title).containsExactly("Candidate 1", "Candidate 5");
        // The member's whole list, the parsed mood ("tense" names no genre: no filter) and the limit.
        verify(pool).forGroup(argThat(t -> t.size() == 1 && t.getFirst().size() == 15),
                argThat(f -> !f.mood().filters() && f.maxRuntime() == 120 && !f.includeWatched()));

        String context = chat.userMessages().getFirst();
        assertThat(context).contains("max runtime: 120 minutes").contains("mood they asked for: something tense")
                .contains("<participant name=\"Tim\">").contains("<top_12>").contains("<bottom_5>\n#13 | tmdb:1013")
                .contains("<candidates>\ntmdb:1 | Candidate 1 (2010)")
                // Shared format: no companions, no review text.
                .doesNotContain("with: Sam").doesNotContain("<review>");
    }

    @Test
    void pickOutsideThePool_isRetried() {
        chat.answers(MovieNightPick.class, answer(603, 1, 2, "Tim"), answer(4, 1, 2, "Tim"));

        assertThat(service.pick(new MovieNightRequest(null, null, null, null, null, null)).pick().tmdbId()).isEqualTo(4L);
        assertThat(chat.userMessages().get(1)).contains("pick.tmdbId was 603, which is not a tmdb id from <candidates>");
    }

    @Test
    void repeatedFilmsOrUnknownPeople_failGrounding() {
        chat.answers(MovieNightPick.class, answer(1, 1, 2, "Tim"), answer(1, 2, 3, "Someone Else"));

        assertThatThrownBy(() -> service.pick(new MovieNightRequest(null, null, null, null, null, null))).isInstanceOf(AiOutputException.class);
        assertThat(chat.userMessages().get(1)).contains("not three different films");
    }

    @Test
    void tooFewCandidates_isNotEnoughData_withAHint() {
        when(pool.forGroup(anyList(), any())).thenReturn(pool(CANDIDATES.subList(0, 2)));

        assertThatThrownBy(() -> service.pick(new MovieNightRequest(null, 70, null, null, null, null)))
                .isInstanceOf(NotEnoughDataException.class).hasMessageContaining("under 70 minutes");
        assertThat(chat.calls()).isZero();
    }

    @Test
    void moodWithNoLikedMatch_tellsTheModelToFavourPopularFilms() {
        when(pool.forGroup(anyList(), any())).thenReturn(new CandidatePool.Pool(CANDIDATES, CandidatePool.Source.MOOD_POPULAR, List.of()));
        chat.answers(MovieNightPick.class, answer(1, 2, 3, "Tim"));

        service.pick(new MovieNightRequest(null, 140, "chinese romance", null, null, null));

        verify(pool).forGroup(anyList(), argThat(f -> f.mood().genreIds().contains(10749L) && f.mood().languages().contains("zh") && f.maxRuntime() == 140));
        assertThat(chat.userMessages().getFirst())
                .contains("candidates: nobody has liked Romance films in Chinese yet, so these are the most popular ones")
                .contains("Prefer the better-known films");
    }

    @Test
    void moodFromFavourites_namesTheLikedFilmsItGrewFrom() {
        var seed = AiTestSupport.taste(7L, 15, LocalDate.of(2026, 10, 1)).entries().getFirst();
        when(pool.forGroup(anyList(), any())).thenReturn(new CandidatePool.Pool(CANDIDATES, CandidatePool.Source.MOOD_FAVOURITES, List.of(seed)));
        chat.answers(MovieNightPick.class, answer(1, 2, 3, "Tim"));

        service.pick(new MovieNightRequest(null, null, "a comedy", null, null, null));

        assertThat(chat.userMessages().getFirst())
                .contains("candidates: mostly Comedy films like ones the group liked (Film 1); pick and backups must fit the mood");
    }

    @Test
    void tooFewForAMood_namesTheMoodAndTheLimit() {
        assertThat(MovieNightService.tooFew(new NightFilters(Mood.parse("chinese romance"), 140, null, null, false)))
                .isEqualTo("Couldn't find enough unwatched Romance films in Chinese under 140 minutes. Try a longer limit or a different mood.");
        assertThat(MovieNightService.tooFew(new NightFilters(Mood.parse("scary"), null, null, null, false)))
                .isEqualTo("Couldn't find enough unwatched Horror films. Try a different mood.");
        assertThat(MovieNightService.tooFew(NightFilters.NONE)).isEqualTo("Couldn't find enough unwatched films. Try again later.");
        // Years, all three loosenable filters, and rewatches allowed (so not "unwatched").
        assertThat(MovieNightService.tooFew(new NightFilters(Mood.parse("korean thriller"), 120, 1990, 2005, true)))
                .isEqualTo("Couldn't find enough Thriller films in Korean from 1990–2005 under 120 minutes."
                        + " Try a longer limit, a wider year range or a different mood.");
        assertThat(MovieNightService.tooFew(new NightFilters(Mood.NONE, null, 2020, null, false)))
                .isEqualTo("Couldn't find enough unwatched films from 2020 on. Try a wider year range.");
    }

    @Test
    void yearsAndRewatches_reachThePool_andThePromptSaysWhoHasSeenWhat() {
        // Candidate 2 is also on the member's list (tmdb 1002 is their #2): a rewatch.
        List<MovieFacts> withRewatch = List.of(CANDIDATES.get(0), CANDIDATES.get(1),
                new MovieFacts(1002L, "Film 2", 2002, List.of("Drama"), 100, "Plot", "/p2.jpg", "en"));
        when(pool.forGroup(anyList(), any())).thenReturn(pool(withRewatch));
        chat.answers(MovieNightPick.class, answer(1002, 1, 2, "Tim"));

        service.pick(new MovieNightRequest(null, null, null, true, 1995, 2010));

        verify(pool).forGroup(anyList(), argThat(f -> f.includeWatched() && f.fromYear() == 1995 && f.toYear() == 2010));
        assertThat(chat.userMessages().getFirst())
                .contains("release years: 1995–2010 (every candidate already fits)")
                .contains("rewatches: welcome")
                .contains("<already_seen>\ntmdb:1002 | Film 2 | Tim: liked it, 9.7/10\n</already_seen>");
    }

    @Test
    void withoutRewatches_thereIsNoAlreadySeenSection() {
        chat.answers(MovieNightPick.class, answer(1, 2, 3, "Tim"));

        service.pick(new MovieNightRequest(null, null, null, null, null, null));

        assertThat(chat.userMessages().getFirst()).doesNotContain("<already_seen>").doesNotContain("rewatches");
    }

    @Test
    void participantWithAThinList_isNotEnoughData() {
        when(loader.load(7L)).thenReturn(AiTestSupport.taste(7L, 2, LocalDate.of(2026, 10, 1)));

        assertThatThrownBy(() -> service.pick(new MovieNightRequest(null, null, null, null, null, null)))
                .isInstanceOf(NotEnoughDataException.class).hasMessageStartingWith("Tim needs at least 3");
        verifyNoInteractions(pool);
    }
}
