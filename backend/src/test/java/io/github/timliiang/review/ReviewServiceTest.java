package io.github.timliiang.review;

import io.github.timliiang.common.exception.ConflictException;
import io.github.timliiang.common.exception.FieldValidationException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.movie.Movie;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.review.dto.ReviewCreateRequest;
import io.github.timliiang.review.dto.ReviewDetailResponse;
import io.github.timliiang.review.dto.ReviewResponse;
import io.github.timliiang.review.dto.RewatchRequest;
import io.github.timliiang.review.dto.WatchInput;
import io.github.timliiang.security.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private ReviewWatchRepository watchRepository;

    @Mock
    private AuthService authService;

    @Mock
    private MovieService movieService;

    @InjectMocks
    private ReviewService reviewService;

    private static final WatchInput BLANK_WATCH = new WatchInput(null, null, null, null, "", null);

    // --- create ---

    @Test
    void createReview_shouldThrowWhenTmdbNotFound() {
        when(movieService.getOrFetchMovie(anyLong())).thenThrow(new ResourceNotFoundException("TMDB id does not exist"));

        assertThrows(ResourceNotFoundException.class,
                () -> reviewService.createReview(create(ReviewTier.LIKED, 0, BLANK_WATCH)));
        verify(reviewRepository, never()).saveAll(any());
    }

    @Test
    void createReview_shouldThrowConflictWhenAlreadyReviewed() {
        signedIn(1L);
        when(movieService.getOrFetchMovie(11L)).thenReturn(movie(5L));
        when(reviewRepository.existsByUserIdAndMovieId(1L, 5L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> reviewService.createReview(create(ReviewTier.LIKED, 0, BLANK_WATCH)));
        verify(reviewRepository, never()).saveAll(any());
        verify(watchRepository, never()).save(any());
    }

    @Test
    void createReview_shouldRejectFutureWatchedDate() {
        WatchInput future = new WatchInput(null, LocalDate.now().plusDays(5), null, null, "", null);

        FieldValidationException e = assertThrows(FieldValidationException.class,
                () -> reviewService.createReview(create(ReviewTier.LIKED, 0, future)));
        assertEquals("watchedDate", e.getField());
        verifyNoInteractions(movieService);
    }

    @Test
    void createReview_shouldRejectUnknownPlatformAndTags() {
        WatchInput badPlatform = new WatchInput(null, null, "betamax", null, "", null);
        WatchInput badTag = new WatchInput(null, null, null, null, "", List.of("mind-bending", "boring"));
        WatchInput tooMany = new WatchInput(null, null, null, null, "",
                List.of("funny", "scary", "slow-burn", "tearjerker", "feel-good", "hidden-gem"));

        assertEquals("platform", assertThrows(FieldValidationException.class,
                () -> reviewService.createReview(create(ReviewTier.FINE, 0, badPlatform))).getField());
        assertEquals("tags", assertThrows(FieldValidationException.class,
                () -> reviewService.createReview(create(ReviewTier.FINE, 0, badTag))).getField());
        assertEquals("tags", assertThrows(FieldValidationException.class,
                () -> reviewService.createReview(create(ReviewTier.FINE, 0, tooMany))).getField());
    }

    // The heart of it: the new film goes in at the chosen index and the whole tier is rescored.
    @Test
    void createReview_shouldInsertAtPositionAndRescoreTheTier() {
        signedIn(1L);
        when(movieService.getOrFetchMovie(11L)).thenReturn(movie(5L));
        Review best = ranked(100L, ReviewTier.LIKED, 0);
        Review worst = ranked(101L, ReviewTier.LIKED, 1);
        when(reviewRepository.findTier(1L, ReviewTier.LIKED)).thenReturn(List.of(best, worst));

        // Liked it, and the head-to-heads put it between the two.
        reviewService.createReview(create(ReviewTier.LIKED, 1, BLANK_WATCH));

        List<Review> saved = savedTier();
        assertThat(saved).extracting(Review::getId).containsExactly(100L, null, 101L);
        assertThat(saved).extracting(Review::getTierPosition).containsExactly(0, 1, 2);
        // Three films span LIKED's slice: 10.0, the middle (83.5 tenths -> 8.4), 6.7.
        assertThat(saved).extracting(Review::getScore).containsExactly(10.0, 8.4, 6.7);
        assertEquals(ReviewTier.LIKED, saved.get(1).getTier());
    }

    @Test
    void createReview_shouldClampAPositionPastTheEndToTheBottom() {
        signedIn(1L);
        when(movieService.getOrFetchMovie(11L)).thenReturn(movie(5L));
        when(reviewRepository.findTier(1L, ReviewTier.FINE)).thenReturn(List.of(ranked(100L, ReviewTier.FINE, 0)));

        reviewService.createReview(create(ReviewTier.FINE, 7, BLANK_WATCH));

        assertThat(savedTier()).extracting(Review::getId).containsExactly(100L, null);
    }

    @Test
    void createReview_shouldLogTheFirstWatch_tidied() {
        signedIn(1L);
        when(movieService.getOrFetchMovie(11L)).thenReturn(movie(5L));
        WatchInput input = new WatchInput(3, LocalDate.of(2026, 6, 27), "netflix", "  Sam  ", "  Loved it  ",
                List.of("funny", "funny", "rewatchable"));

        reviewService.createReview(create(ReviewTier.LIKED, 0, input));

        ArgumentCaptor<ReviewWatch> watch = ArgumentCaptor.forClass(ReviewWatch.class);
        verify(watchRepository).save(watch.capture());
        assertEquals(3, watch.getValue().getViewingNumber());
        assertEquals("netflix", watch.getValue().getPlatform());
        assertEquals("Sam", watch.getValue().getWatchedWith());
        assertEquals("Loved it", watch.getValue().getReviewText());
        assertThat(watch.getValue().getTags()).containsExactly("funny", "rewatchable");
    }

    @Test
    void createReview_shouldDefaultToAFirstWatch() {
        signedIn(1L);
        when(movieService.getOrFetchMovie(11L)).thenReturn(movie(5L));

        reviewService.createReview(create(ReviewTier.LIKED, 0, new WatchInput(null, null, " ", null, null, null)));

        ArgumentCaptor<ReviewWatch> watch = ArgumentCaptor.forClass(ReviewWatch.class);
        verify(watchRepository).save(watch.capture());
        assertEquals(1, watch.getValue().getViewingNumber());
        assertNull(watch.getValue().getPlatform());
        assertEquals("", watch.getValue().getReviewText());
        assertThat(watch.getValue().getTags()).isEmpty();
    }

    // --- rewatch (re-review) ---

    @Test
    void rewatch_shouldMoveTheFilmToItsNewTier_andCloseTheGapInTheOld() {
        signedIn(1L);
        Review film = ranked(7L, ReviewTier.FINE, 0);
        Review otherFine = ranked(8L, ReviewTier.FINE, 1);
        Review liked = ranked(9L, ReviewTier.LIKED, 0);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(film));
        when(reviewRepository.findTier(1L, ReviewTier.FINE)).thenReturn(List.of(film, otherFine));
        when(reviewRepository.findTier(1L, ReviewTier.LIKED)).thenReturn(List.of(liked));
        when(watchRepository.findByReviewIdOrderByViewingNumberDesc(7L)).thenReturn(List.of(watch(7L, 2)));

        // Second time round, they liked it more than their current favourite.
        reviewService.rewatch(7L, new RewatchRequest(ReviewTier.LIKED, 0, BLANK_WATCH));

        // Old tier closes up: the remaining FINE film is now that tier's only one.
        assertEquals(0, otherFine.getTierPosition());
        assertEquals(5.0, otherFine.getScore());
        // New tier: the rewatched film on top.
        assertEquals(ReviewTier.LIKED, film.getTier());
        assertEquals(0, film.getTierPosition());
        assertEquals(10.0, film.getScore());
        assertEquals(1, liked.getTierPosition());
        assertEquals(6.7, liked.getScore());
    }

    @Test
    void rewatch_shouldNumberTheNewWatchOnePastTheLast() {
        signedIn(1L);
        Review film = ranked(7L, ReviewTier.FINE, 0);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(film));
        when(reviewRepository.findTier(1L, ReviewTier.FINE)).thenReturn(List.of(film));
        when(watchRepository.findByReviewIdOrderByViewingNumberDesc(7L)).thenReturn(List.of(watch(7L, 4), watch(7L, 3)));

        // viewingNumber in the body is ignored: the server counts.
        reviewService.rewatch(7L, new RewatchRequest(ReviewTier.FINE, 0, new WatchInput(1, null, null, null, "Still fine", null)));

        ArgumentCaptor<ReviewWatch> saved = ArgumentCaptor.forClass(ReviewWatch.class);
        verify(watchRepository).save(saved.capture());
        assertEquals(5, saved.getValue().getViewingNumber());
        assertEquals("Still fine", saved.getValue().getReviewText());
        // Same tier, same spot: still that tier's only film.
        assertEquals(0, film.getTierPosition());
    }

    @Test
    void rewatch_shouldRefuseSomeoneElsesReview() {
        when(authService.getCurrentUserId()).thenReturn(2L);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(ranked(7L, ReviewTier.FINE, 0)));

        assertThrows(AccessDeniedException.class,
                () -> reviewService.rewatch(7L, new RewatchRequest(ReviewTier.LIKED, 0, BLANK_WATCH)));
        verify(watchRepository, never()).save(any());
        verify(reviewRepository, never()).saveAll(any());
    }

    // --- edit ---

    @Test
    void updateReview_shouldChangeTheLatestWatch_butNeverTheRank() {
        signedIn(1L);
        Review film = ranked(7L, ReviewTier.FINE, 0);
        ReviewWatch latest = watch(7L, 2);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(film));
        when(watchRepository.findByReviewIdOrderByViewingNumberDesc(7L)).thenReturn(List.of(latest, watch(7L, 1)));

        reviewService.updateReview(7L, new WatchInput(null, LocalDate.of(2026, 6, 29), "theater", null, "Fixed a typo", List.of("funny")));

        assertEquals("Fixed a typo", latest.getReviewText());
        assertEquals("theater", latest.getPlatform());
        assertEquals(2, latest.getViewingNumber());
        verify(watchRepository).save(latest);
        verify(reviewRepository, never()).findTier(any(), any());
        verify(reviewRepository, never()).saveAll(any());
    }

    @Test
    void updateReview_shouldRefuseAViewingNumberAtOrBelowTheEarlierWatch() {
        signedIn(1L);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(ranked(7L, ReviewTier.FINE, 0)));
        when(watchRepository.findByReviewIdOrderByViewingNumberDesc(7L)).thenReturn(List.of(watch(7L, 4), watch(7L, 3)));

        FieldValidationException e = assertThrows(FieldValidationException.class,
                () -> reviewService.updateReview(7L, new WatchInput(3, null, null, null, "", null)));
        assertEquals("viewingNumber", e.getField());
        verify(watchRepository, never()).save(any());
    }

    @Test
    void updateReview_shouldLetAFirstEntryBeRenumbered() {
        signedIn(1L);
        ReviewWatch only = watch(7L, 1);
        when(reviewRepository.findById(7L)).thenReturn(Optional.of(ranked(7L, ReviewTier.FINE, 0)));
        when(watchRepository.findByReviewIdOrderByViewingNumberDesc(7L)).thenReturn(List.of(only));

        // "Actually I'd seen it twice before."
        reviewService.updateReview(7L, new WatchInput(3, null, null, null, "", null));

        assertEquals(3, only.getViewingNumber());
    }

    @Test
    void updateReview_shouldThrowWhenReviewNotFound() {
        when(reviewRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> reviewService.updateReview(1L, BLANK_WATCH));
        verify(watchRepository, never()).save(any());
    }

    @Test
    void updateReview_shouldThrowWhenUserDoesNotOwnReview() {
        when(reviewRepository.findById(anyLong())).thenReturn(Optional.of(ranked(1L, ReviewTier.FINE, 0)));
        when(authService.getCurrentUserId()).thenReturn(2L);

        assertThrows(AccessDeniedException.class, () -> reviewService.updateReview(1L, BLANK_WATCH));
        verify(watchRepository, never()).save(any());
    }

    // --- delete ---

    @Test
    void deleteReview_shouldRemoveItsWatches_andCloseTheGap() {
        signedIn(1L);
        Review top = ranked(1L, ReviewTier.DISLIKED, 0);
        Review gone = ranked(2L, ReviewTier.DISLIKED, 1);
        Review bottom = ranked(3L, ReviewTier.DISLIKED, 2);
        when(reviewRepository.findById(2L)).thenReturn(Optional.of(gone));
        // The delete may or may not have been flushed when the tier is re-read; either way it must go.
        when(reviewRepository.findTier(1L, ReviewTier.DISLIKED)).thenReturn(List.of(top, gone, bottom));

        reviewService.deleteReview(2L);

        verify(watchRepository).deleteByReviewId(2L);
        verify(reviewRepository).delete(gone);
        assertThat(savedTier()).containsExactly(top, bottom);
        assertEquals(1, bottom.getTierPosition());
        assertEquals(0.0, bottom.getScore());
        verify(reviewRepository).clearFavouriteIfMatches(1L, gone.getMovieId());
    }

    @Test
    void deleteReview_shouldThrowWhenReviewNotFound() {
        when(reviewRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> reviewService.deleteReview(1L));
        verify(reviewRepository, never()).delete(any(Review.class));
    }

    @Test
    void deleteReview_shouldThrowWhenUserDoesNotOwnReview() {
        when(reviewRepository.findById(anyLong())).thenReturn(Optional.of(ranked(1L, ReviewTier.FINE, 0)));
        when(authService.getCurrentUserId()).thenReturn(2L);

        assertThrows(AccessDeniedException.class, () -> reviewService.deleteReview(1L));
        verify(reviewRepository, never()).delete(any(Review.class));
        verify(watchRepository, never()).deleteByReviewId(any());
    }

    // --- reads ---

    @Test
    void findMine_shouldReturnTheReviewWithItsRanks() {
        signedIn(1L);
        Review review = ranked(7L, ReviewTier.FINE, 1);
        review.setScore(4.2);
        when(movieService.findStored(11L)).thenReturn(Optional.of(movie(5L)));
        when(reviewRepository.findByUserIdAndMovieId(1L, 5L)).thenReturn(Optional.of(review));
        when(watchRepository.findByReviewIdOrderByViewingNumberDesc(7L)).thenReturn(List.of(watch(7L, 2), watch(7L, 1)));
        when(reviewRepository.countByUserIdAndTier(1L, ReviewTier.LIKED)).thenReturn(10L);
        when(reviewRepository.countByUserIdAndTier(1L, ReviewTier.FINE)).thenReturn(4L);
        when(reviewRepository.countByUserId(1L)).thenReturn(20L);

        ReviewDetailResponse mine = reviewService.findMine(11L).orElseThrow();

        assertEquals(4.2, mine.score());
        assertEquals(2, mine.tierRank());
        assertEquals(4, mine.tierSize());
        // Ten LIKED films come first, then this is FINE's #2.
        assertEquals(12, mine.overallRank());
        assertEquals(20, mine.rankedCount());
        assertEquals(2, mine.watchCount());
        assertEquals(2, mine.watches().getFirst().viewingNumber());
    }

    @Test
    void findMine_shouldBeEmptyWhenFilmNeverReviewed() {
        signedIn(1L);
        when(movieService.findStored(11L)).thenReturn(Optional.empty());

        assertTrue(reviewService.findMine(11L).isEmpty());
        verify(reviewRepository, never()).findByUserIdAndMovieId(any(), any());
    }

    @Test
    void findByUserId_shouldReturnPageOnSuccess() {
        Review review = ranked(1L, ReviewTier.FINE, 0);
        review.setScore(5.0);
        Pageable pageable = PageRequest.of(0, 10);
        when(reviewRepository.findByUserId(1L, pageable)).thenReturn(new PageImpl<>(List.of(review)));

        Page<ReviewResponse> response = reviewService.findByUserId(1L, pageable);

        assertEquals(1, response.getTotalElements());
        assertEquals(5.0, response.getContent().getFirst().score());
    }

    // --- helpers ---

    private void signedIn(Long userId) {
        when(authService.getCurrentUserId()).thenReturn(userId);
    }

    private static ReviewCreateRequest create(ReviewTier tier, int position, WatchInput watch) {
        return new ReviewCreateRequest(11L, tier, position, watch);
    }

    private static Movie movie(Long id) {
        Movie m = new Movie();
        m.setId(id);
        return m;
    }

    private static Review ranked(Long id, ReviewTier tier, int position) {
        Review r = new Review();
        r.setId(id);
        r.setUserId(1L);
        r.setMovieId(id + 1000);
        r.setTier(tier);
        r.setTierPosition(position);
        return r;
    }

    private static ReviewWatch watch(Long reviewId, int viewingNumber) {
        ReviewWatch w = new ReviewWatch();
        w.setReviewId(reviewId);
        w.setViewingNumber(viewingNumber);
        return w;
    }

    // The tier list as place()/deleteReview last saved it. Copied: the service may reuse the list.
    @SuppressWarnings("unchecked")
    private List<Review> savedTier() {
        ArgumentCaptor<List<Review>> captor = ArgumentCaptor.forClass(List.class);
        verify(reviewRepository, atLeastOnce()).saveAll(captor.capture());
        return new ArrayList<>(captor.getValue());
    }
}
