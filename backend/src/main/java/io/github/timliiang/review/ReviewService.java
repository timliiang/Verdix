package io.github.timliiang.review;

import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.common.exception.ConflictException;
import io.github.timliiang.common.exception.FieldValidationException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.movie.Movie;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.movie.detail.RatingSummary;
import io.github.timliiang.review.dto.MovieReviewResponse;
import io.github.timliiang.review.dto.MyReviewResponse;
import io.github.timliiang.review.dto.RankedFilm;
import io.github.timliiang.review.dto.ReviewCreateRequest;
import io.github.timliiang.review.dto.ReviewDetailResponse;
import io.github.timliiang.review.dto.ReviewResponse;
import io.github.timliiang.review.dto.RewatchRequest;
import io.github.timliiang.review.dto.WatchInput;
import io.github.timliiang.review.dto.WatchResponse;
import io.github.timliiang.security.AuthService;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

// Reviews as a Beli-style ranked list.
//
// How a film gets its score:
//   1. The member picks a tier (liked / fine / didn't like).
//   2. The browser runs head-to-heads against films already in that tier: a binary search, so each
//      answer halves the range the new film can land in, and a tier of n films needs at most
//      ceil(log2(n + 1)) answers (7 for 100 films), never one per film.
//   3. The resulting index arrives here; place() inserts the film there and renumber() gives every
//      film in the tier its new position and score (ReviewTier.scoreAt).
//
// Step 3 rescoring the whole tier is the point, not a side effect: a score is "how high in my list
// is this", so one new film nudges its neighbours' scores too. That is O(n) per write, which at a
// person's film count (hundreds) is nothing, and it means positions are rewritten as a clean 0..n-1
// every time, so even a list left with a gap or a tie (two writes racing) is repaired by the next.
//
// Ranks live on Review; what someone wrote and when they watched lives on ReviewWatch, one per
// viewing. Edit changes the latest watch and never the rank; re-review (rewatch) adds a watch and
// re-ranks.
@Service
@AllArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ReviewWatchRepository watchRepository;
    private final AuthService authService;
    private final MovieService movieService;

    public Page<ReviewResponse> findByUserId(Long userId, Pageable pageable) {
        return reviewRepository.findByUserId(userId, pageable)
                .map(ReviewResponse::from);
    }

    public Page<ReviewResponse> findByMovieId(Long movieId, Pageable pageable) {
        return reviewRepository.findByMovieId(movieId, pageable)
                .map(ReviewResponse::from);
    }

    // The film page's two reads. A film with no reviews has no movies row, so both answer "empty"
    // rather than 404: an unreviewed film is the normal case, not an error.
    public RatingSummary summarizeByTmdbId(Long tmdbId) {
        return movieService.findStored(tmdbId)
                .map(movie -> RatingSummary.of(reviewRepository.findScoresByMovieId(movie.getId())))
                .orElseGet(RatingSummary::empty);
    }

    public Page<MovieReviewResponse> findPublicByTmdbId(Long tmdbId, Pageable pageable) {
        return movieService.findStored(tmdbId)
                .map(movie -> reviewRepository.findPublicByMovieId(movie.getId(),
                        authService.findCurrentUserId().orElse(-1L), pageable))
                .orElseGet(() -> Page.empty(pageable));
    }

    // The signed-in member's review of a film, in full, if they wrote one. Empty (not an error)
    // when they haven't, or when nobody has reviewed the film yet (no movies row). Read-only, so
    // looking never stores the film.
    @Transactional(readOnly = true)
    public Optional<ReviewDetailResponse> findMine(Long tmdbId) {
        Long userId = authService.getCurrentUserId();
        return movieService.findStored(tmdbId)
                .flatMap(movie -> reviewRepository.findByUserIdAndMovieId(userId, movie.getId()))
                .map(this::detail);
    }

    // "Your reviews": the signed-in member's reviews with their films. The member comes from the
    // token, never from the request, so this can only ever list the caller's own reviews.
    public Page<MyReviewResponse> findMyReviews(Pageable pageable) {
        return findWithFilm(authService.getCurrentUserId(), ReviewFilter.NONE, pageable);
    }

    // Any member's reviews with their films, filtered. Used by profile pages; the caller decides
    // whose (ProfileService resolves the username).
    public Page<MyReviewResponse> findWithFilm(Long userId, ReviewFilter filter, Pageable pageable) {
        return reviewRepository.findWithFilm(userId, filter.genre(), filter.tier(),
                filter.fromYear(), filter.toYear(), pageable);
    }

    // One tier of the signed-in member's list, best first: the opponents for the head-to-heads.
    public List<RankedFilm> findMyRanking(ReviewTier tier) {
        return reviewRepository.findRankedFilms(authService.getCurrentUserId(), tier);
    }

    // A first review: rank the film, and log the first watch. One transaction, so a review never
    // exists without its watch (the list queries rely on that) or a half-renumbered tier.
    @Transactional
    public ReviewDetailResponse createReview(ReviewCreateRequest request) {
        WatchInput input = request.watch();
        validateWatch(input);
        Long userId = authService.getCurrentUserId();
        // Validate movieId
        Movie movie = movieService.getOrFetchMovie(request.tmdbId());

        if (reviewRepository.existsByUserIdAndMovieId(userId, movie.getId()))
            throw new ConflictException("You've already reviewed this film. Edit your review instead.");

        Review review = new Review();
        review.setUserId(userId);
        review.setMovieId(movie.getId());
        place(review, request.tier(), request.position());

        ReviewWatch watch = new ReviewWatch();
        watch.setReviewId(review.getId());
        watch.setViewingNumber(input.viewingNumber() == null ? 1 : input.viewingNumber());
        apply(watch, input);
        watchRepository.save(watch);

        return detail(review);
    }

    // Edit: corrects the latest watch's details. Never moves the film; that is re-review's job.
    // A replace, like any PUT: a field left null is cleared. The one exception is viewingNumber,
    // where null means "leave it", since the form only offers it for a first watch.
    @Transactional
    public ReviewDetailResponse updateReview(Long reviewId, WatchInput input) {
        validateWatch(input);
        Review review = verifyReview(reviewId);
        verifyOwnership(review);

        List<ReviewWatch> watches = watchRepository.findByReviewIdOrderByViewingNumberDesc(reviewId);
        ReviewWatch latest = watches.isEmpty() ? newWatch(reviewId, 1) : watches.getFirst();
        if (input.viewingNumber() != null) {
            // Viewings only count up: the latest can't be numbered at or below the one before it.
            int floor = watches.size() > 1 ? watches.get(1).getViewingNumber() + 1 : 1;
            if (input.viewingNumber() < floor)
                throw new FieldValidationException("viewingNumber",
                        "You've already logged " + (floor - 1) + " earlier watches, so this one is at least #" + floor + ".");
            latest.setViewingNumber(input.viewingNumber());
        }
        apply(latest, input);
        watchRepository.save(latest);

        return detail(review);
    }

    // Re-review: "I watched it again". A new watch, numbered one past the last, and a fresh
    // ranking, since a rewatch is when opinions change. The old watches stay as history.
    @Transactional
    public ReviewDetailResponse rewatch(Long reviewId, RewatchRequest request) {
        WatchInput input = request.watch();
        validateWatch(input);
        Review review = verifyReview(reviewId);
        verifyOwnership(review);

        List<ReviewWatch> watches = watchRepository.findByReviewIdOrderByViewingNumberDesc(reviewId);
        int next = watches.isEmpty() ? 1 : watches.getFirst().getViewingNumber() + 1;
        if (next > 999) throw new BadRequestException("That's 999 watches. Verdix stops counting there.");

        place(review, request.tier(), request.position());

        ReviewWatch watch = newWatch(reviewId, next);
        apply(watch, input);
        watchRepository.save(watch);

        return detail(review);
    }

    // One transaction: the review, its watches and, if it was the member's pinned favourite, the
    // pin all go together, and the tier closes the gap it left. Either all of it happens or none,
    // so a profile never points at a review that is gone.
    @Transactional
    public void deleteReview(Long reviewId) {
        Review review = verifyReview(reviewId);
        verifyOwnership(review);

        watchRepository.deleteByReviewId(reviewId);
        reviewRepository.delete(review);
        List<Review> rest = new ArrayList<>(reviewRepository.findTier(review.getUserId(), review.getTier()));
        rest.removeIf(r -> r.getId().equals(reviewId));
        renumber(rest, review.getTier());
        reviewRepository.saveAll(rest);
        reviewRepository.clearFavouriteIfMatches(review.getUserId(), review.getMovieId());
    }

    // --- Ranking ---

    // Puts review at index position of tier (0 = top), counting in the tier without this review.
    // A film moving to another tier leaves its old one first, and that tier closes up behind it.
    // Saves everything it touched; a new review gets its id here.
    private void place(Review review, ReviewTier tier, int position) {
        ReviewTier previous = review.getTier();
        if (previous != null && previous != tier) {
            List<Review> old = new ArrayList<>(reviewRepository.findTier(review.getUserId(), previous));
            old.removeIf(r -> r.getId().equals(review.getId()));
            renumber(old, previous);
            reviewRepository.saveAll(old);
        }

        List<Review> list = new ArrayList<>(reviewRepository.findTier(review.getUserId(), tier));
        if (review.getId() != null) list.removeIf(r -> r.getId().equals(review.getId()));
        // Clamped, not rejected: the browser counted positions in the list it fetched, and a film
        // deleted in another tab since then makes "the end" one shorter. Landing at the bottom is
        // the right reading of "below everything I compared it with".
        list.add(Math.clamp(position, 0, list.size()), review);
        review.setTier(tier);
        renumber(list, tier);
        reviewRepository.saveAll(list);
    }

    // Positions 0..n-1 in list order, and each film's score from its new position.
    static void renumber(List<Review> tierList, ReviewTier tier) {
        int n = tierList.size();
        for (int i = 0; i < n; i++) {
            Review r = tierList.get(i);
            r.setTierPosition(i);
            r.setScore(tier.scoreAt(i, n));
        }
    }

    // The member's full view of one review: its watches, and where it ranks in their tier and
    // overall. Overall rank counts every film in the tiers above (LIKED before FINE before
    // DISLIKED), which is why ReviewTier is declared best first.
    private ReviewDetailResponse detail(Review review) {
        Long userId = review.getUserId();
        List<WatchResponse> watches = watchRepository.findByReviewIdOrderByViewingNumberDesc(review.getId())
                .stream().map(WatchResponse::from).toList();
        int above = 0;
        for (ReviewTier t : ReviewTier.values()) {
            if (t == review.getTier()) break;
            above += (int) reviewRepository.countByUserIdAndTier(userId, t);
        }
        int tierRank = review.getTierPosition() + 1;
        return new ReviewDetailResponse(
                review.getId(),
                review.getMovieId(),
                review.getTier(),
                review.getScore(),
                tierRank,
                (int) reviewRepository.countByUserIdAndTier(userId, review.getTier()),
                above + tierRank,
                (int) reviewRepository.countByUserId(userId),
                watches.isEmpty() ? 0 : watches.getFirst().viewingNumber(),
                watches,
                review.getCreatedAt());
    }

    // --- Watch details ---

    private static ReviewWatch newWatch(Long reviewId, int viewingNumber) {
        ReviewWatch w = new ReviewWatch();
        w.setReviewId(reviewId);
        w.setViewingNumber(viewingNumber);
        return w;
    }

    // Copies the form onto a watch, tidied: blank text becomes null (or "" for the review text,
    // which is never null), and repeated tags collapse to one, first pick first.
    private static void apply(ReviewWatch w, WatchInput in) {
        w.setWatchedDate(in.watchedDate());
        w.setPlatform(blankToNull(in.platform()));
        w.setWatchedWith(blankToNull(in.watchedWith()));
        w.setReviewText(in.reviewText() == null ? "" : in.reviewText().strip());
        w.setTags(in.tags() == null ? new ArrayList<>() : new ArrayList<>(new LinkedHashSet<>(in.tags())));
    }

    // The rules @Valid can't express: whitelists and "not in the future". Field errors, so the
    // form shows each message under the control it is about.
    private static void validateWatch(WatchInput in) {
        validateWatchedDate(in.watchedDate());
        String platform = blankToNull(in.platform());
        if (platform != null && !WatchOptions.PLATFORMS.contains(platform))
            throw new FieldValidationException("platform", "Pick a platform from the list.");
        if (in.tags() != null) {
            if (in.tags().stream().anyMatch(t -> !WatchOptions.TAGS.contains(t)))
                throw new FieldValidationException("tags", "Pick tags from the list.");
            if (new LinkedHashSet<>(in.tags()).size() > WatchOptions.MAX_TAGS)
                throw new FieldValidationException("tags", "Pick at most " + WatchOptions.MAX_TAGS + " tags.");
        }
    }

    // No watching films in the future. Not @PastOrPresent on the DTO: that compares against the
    // server's date, and a member east of the server (say UTC+10, early morning) would have their
    // own "today" rejected. Allowing one day past UTC covers every timezone (they run to UTC+14).
    private static void validateWatchedDate(LocalDate watchedDate) {
        if (watchedDate != null && watchedDate.isAfter(LocalDate.now(ZoneOffset.UTC).plusDays(1)))
            throw new FieldValidationException("watchedDate", "The watched date can't be in the future.");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private Review verifyReview(Long reviewId) {
        return reviewRepository.findById(reviewId).orElseThrow(
                () -> new ResourceNotFoundException("Review with id " + reviewId + " not found")
        );
    }

    private void verifyOwnership(Review review) {
        if (!review.getUserId().equals(authService.getCurrentUserId()))
            throw new AccessDeniedException("You are not authorized to perform this action.");
    }

}
