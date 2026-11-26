package io.github.timliiang.profile;

import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.movie.Movie;
import io.github.timliiang.movie.MovieService;
import io.github.timliiang.profile.dto.GenreCount;
import io.github.timliiang.profile.dto.ProfileResponse;
import io.github.timliiang.profile.dto.ProfileStats;
import io.github.timliiang.review.ReviewFilter;
import io.github.timliiang.review.ReviewRepository;
import io.github.timliiang.review.ReviewService;
import io.github.timliiang.review.dto.MyReviewResponse;
import io.github.timliiang.security.AuthService;
import io.github.timliiang.user.User;
import io.github.timliiang.user.UserRepository;
import io.github.timliiang.user.avatar.AvatarStorage;
import io.github.timliiang.user.dto.UserResponse;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Comparator;
import java.util.List;

// Profile pages: reading anyone's profile by username, and the owner's own edits (photo, favourite).
//
// Reads take a username from the URL; writes never do. They act on the token's member only, so
// there is no request that could change someone else's profile.
@Service
@AllArgsConstructor
public class ProfileService {

    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewService reviewService;
    private final MovieService movieService;
    private final AuthService authService;
    private final AvatarStorage avatarStorage;

    // readOnly: one transaction for the five reads, so they see one consistent moment (a review
    // deleted mid-way can't make the count and the genre totals disagree), and Hibernate skips
    // dirty-checking since nothing is written.
    @Transactional(readOnly = true)
    public ProfileResponse getProfile(String username) {
        User user = findByUsername(username);
        Long id = user.getId();

        if (isHiddenFromViewer(user)) {
            return new ProfileResponse(user.getUsername(), user.getDisplayName(), true, user.getImageUrl(),
                    null, null, null, null, List.of(), List.of());
        }

        List<GenreCount> genres = reviewRepository.countGenresByUserId(id).stream()
                .sorted(Comparator.comparing(GenreCount::genre))
                .toList();
        // Most reviews wins. On a tie the alphabetically first genre wins: the name comparator is
        // reversed because max() picks the "largest", and we want "Action" to beat "Drama".
        String topGenre = genres.stream()
                .max(Comparator.comparingLong(GenreCount::count)
                        .thenComparing(GenreCount::genre, Comparator.reverseOrder()))
                .map(GenreCount::genre)
                .orElse(null);
        List<Integer> decades = reviewRepository.findReleaseYearsByUserId(id).stream()
                .map(year -> year / 10 * 10)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
        MyReviewResponse favourite = user.getFavouriteMovieId() == null ? null
                : reviewRepository.findOneWithFilm(id, user.getFavouriteMovieId()).orElse(null);

        ProfileStats stats = new ProfileStats(
                reviewRepository.countByUserId(id),
                reviewRepository.averageRatingByUserId(id),
                topGenre);
        return new ProfileResponse(user.getUsername(), user.getDisplayName(), user.isProfilePrivate(),
                user.getImageUrl(), user.getBio(), user.getCreatedAt(), stats, favourite, genres, decades);
    }

    // 403 for a private profile's reviews, so the list can't be fetched around the page's notice.
    public Page<MyReviewResponse> getReviews(String username, ReviewFilter filter, Pageable pageable) {
        User user = findByUsername(username);
        if (isHiddenFromViewer(user)) throw new AccessDeniedException("This profile is private.");
        return reviewService.findWithFilm(user.getId(), filter, pageable);
    }

    // Private, and the viewer isn't its owner.
    private boolean isHiddenFromViewer(User user) {
        return user.isProfilePrivate() && !user.getUsername().equals(authService.getCurrentUser());
    }

    // The new picture is saved before the old one is deleted, so a failure part-way leaves the
    // member with their old photo rather than none.
    public UserResponse updateAvatar(MultipartFile file) {
        User user = currentUser();
        String previous = user.getImageUrl();
        String url = avatarStorage.store(file);
        user.setImageUrl(url);
        try {
            userRepository.save(user);
        } catch (RuntimeException e) {
            avatarStorage.deleteByUrl(url);
            throw e;
        }
        avatarStorage.deleteByUrl(previous);
        return UserResponse.from(user);
    }

    public void removeAvatar() {
        User user = currentUser();
        String previous = user.getImageUrl();
        user.setImageUrl(null);
        userRepository.save(user);
        avatarStorage.deleteByUrl(previous);
    }

    // Only a film the member reviewed can be their favourite: the profile shows the favourite with
    // their score, and a favourite they never rated would contradict their own list.
    public void setFavourite(Long tmdbId) {
        User user = currentUser();
        Movie movie = movieService.findStored(tmdbId)
                .filter(m -> reviewRepository.existsByUserIdAndMovieId(user.getId(), m.getId()))
                .orElseThrow(() -> new BadRequestException("Review this film before making it your favourite."));
        user.setFavouriteMovieId(movie.getId());
        userRepository.save(user);
    }

    public void clearFavourite() {
        User user = currentUser();
        user.setFavouriteMovieId(null);
        userRepository.save(user);
    }

    private User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("No member is called " + username));
    }

    private User currentUser() {
        return userRepository.findByUsername(authService.getCurrentUser())
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Authentication required"));
    }
}
