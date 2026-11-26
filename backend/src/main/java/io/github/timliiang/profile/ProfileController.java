package io.github.timliiang.profile;

import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.profile.dto.ProfileResponse;
import io.github.timliiang.review.MyReviewSort;
import io.github.timliiang.review.ReviewFilter;
import io.github.timliiang.review.dto.MyReviewResponse;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Member profiles by username, for the /u/:username page. Signed-in only: not in SecurityConfig's
// permitAll list, so no token means 401. Any signed-in member can read any profile.
//
// /api/profiles rather than /api/users/{username}: /api/users/{id} and /api/users/me already live
// there, and "me" or a numeric name would be ambiguous with a username in the same slot.
@RestController
@AllArgsConstructor
@RequestMapping("/api/profiles")
public class ProfileController {

    static final int MAX_PAGE_SIZE = 50;

    private final ProfileService profileService;

    // GET /api/profiles/critic. 404 if no member has that name.
    @GetMapping("/{username}")
    public ResponseEntity<ProfileResponse> get(@PathVariable String username) {
        return ResponseEntity.ok(profileService.getProfile(username));
    }

    // GET /api/profiles/critic/reviews?sort=newest&genre=Drama&minRating=8&maxRating=10&decade=1990
    // Same sorts as "Your reviews" (MyReviewSort); every filter is optional.
    @GetMapping("/{username}/reviews")
    public ResponseEntity<Page<MyReviewResponse>> reviews(
            @PathVariable String username,
            @RequestParam(defaultValue = "rating-desc") String sort,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) Integer maxRating,
            @RequestParam(required = false) Integer decade,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0) throw new BadRequestException("page must be 0 or more");
        if (size < 1 || size > MAX_PAGE_SIZE) throw new BadRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        ReviewFilter filter = ReviewFilter.of(genre, minRating, maxRating, decade);
        PageRequest pageable = PageRequest.of(page, size, MyReviewSort.fromParam(sort).sort());
        return ResponseEntity.ok(profileService.getReviews(username, filter, pageable));
    }
}
