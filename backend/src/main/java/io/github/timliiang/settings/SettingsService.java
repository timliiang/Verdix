package io.github.timliiang.settings;

import io.github.timliiang.ai.cache.AiResultRepository;
import io.github.timliiang.common.exception.FieldValidationException;
import io.github.timliiang.review.MyReviewSort;
import io.github.timliiang.review.ReviewRepository;
import io.github.timliiang.review.ReviewWatchRepository;
import io.github.timliiang.review.dto.WatchResponse;
import io.github.timliiang.review.dto.MyReviewResponse;
import io.github.timliiang.security.AuthService;
import io.github.timliiang.settings.dto.AccountUpdateRequest;
import io.github.timliiang.settings.dto.AppearanceSettings;
import io.github.timliiang.settings.dto.EmailChangeRequest;
import io.github.timliiang.settings.dto.PasswordChangeRequest;
import io.github.timliiang.settings.dto.PrivacySettings;
import io.github.timliiang.settings.dto.SettingsResponse;
import io.github.timliiang.user.User;
import io.github.timliiang.user.UserRepository;
import io.github.timliiang.user.avatar.AvatarStorage;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The signed-in member's settings. Every method acts on the token's member; none takes a user id
// or username, so no request can change anyone else's account.
//
// Sensitive changes (email, password, deleting the account) re-check the current password even
// though the member is signed in: a session can be borrowed (an unlocked laptop, a stolen token),
// and these are the changes that would let a borrower keep the account or destroy it.
@Service
@AllArgsConstructor
public class SettingsService {

    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewWatchRepository watchRepository;
    private final AiResultRepository aiResultRepository;
    private final AuthService authService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AvatarStorage avatarStorage;

    public SettingsResponse get() {
        return SettingsResponse.from(currentUser());
    }

    public SettingsResponse updateAccount(AccountUpdateRequest request) {
        User user = currentUser();
        user.setDisplayName(blankToNull(request.displayName()));
        user.setBio(blankToNull(request.bio()));
        user.setCountry(blankToNull(request.country()));
        return SettingsResponse.from(userRepository.save(user));
    }

    public SettingsResponse changeEmail(EmailChangeRequest request) {
        User user = currentUser();
        checkPassword(user, request.currentPassword(), "currentPassword");
        String email = request.email().strip();
        if (!email.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmail(email))
            throw new FieldValidationException("email", "Another account already uses that email.");
        user.setEmail(email);
        return SettingsResponse.from(userRepository.save(user));
    }

    public void changePassword(PasswordChangeRequest request) {
        User user = currentUser();
        checkPassword(user, request.currentPassword(), "currentPassword");
        if (passwordEncoder.matches(request.newPassword(), user.getPassword()))
            throw new FieldValidationException("newPassword", "Choose a password different from your current one.");
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    public AppearanceSettings updateAppearance(AppearanceSettings settings) {
        User user = currentUser();
        user.setTheme(settings.theme());
        user.setTextSize(settings.textSize());
        user.setReduceMotion(settings.reduceMotion());
        user.setHighContrast(settings.highContrast());
        return AppearanceSettings.from(userRepository.save(user));
    }

    public PrivacySettings updatePrivacy(PrivacySettings settings) {
        User user = currentUser();
        user.setProfilePrivate(settings.profilePrivate());
        user.setHideFromFilmPages(settings.hideFromFilmPages());
        return PrivacySettings.from(userRepository.save(user));
    }

    // "Download my data": everything Verdix stores about the member, readable as JSON. The
    // password hash is left out on purpose: it is not information about the member, and handing it
    // out would only help someone trying to crack it. A LinkedHashMap keeps the keys in this order.
    @Transactional(readOnly = true)
    public Map<String, Object> export() {
        User user = currentUser();
        List<MyReviewResponse> latest = reviewRepository.findWithFilm(user.getId(), null, null, null, null,
                Pageable.unpaged(MyReviewSort.NEWEST.sort())).getContent();
        // Each review with every watch they logged, newest first: the list rows only carry the
        // latest. One query per review is fine for an export, which a member runs rarely.
        List<Map<String, Object>> reviews = latest.stream().map(r -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("review", r);
            entry.put("watches", watchRepository.findByReviewIdOrderByViewingNumberDesc(r.id()).stream()
                    .map(WatchResponse::from).toList());
            return entry;
        }).toList();

        Map<String, Object> account = new LinkedHashMap<>();
        account.put("username", user.getUsername());
        account.put("email", user.getEmail());
        account.put("displayName", user.getDisplayName());
        account.put("bio", user.getBio());
        account.put("country", user.getCountry());
        account.put("profilePhoto", user.getImageUrl());
        account.put("memberSince", user.getCreatedAt());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", Instant.now());
        data.put("account", account);
        data.put("appearance", AppearanceSettings.from(user));
        data.put("privacy", PrivacySettings.from(user));
        data.put("favouriteFilm", user.getFavouriteMovieId() == null ? null
                : reviewRepository.findOneWithFilm(user.getId(), user.getFavouriteMovieId())
                        .map(MyReviewResponse::title).orElse(null));
        data.put("reviews", reviews);
        return data;
    }

    // Deletes the account and everything that belongs to it, in one transaction: reviews and the
    // user row go together or not at all. The photo file is removed after, best effort (a file
    // can't take part in a database transaction, and a leftover file harms nobody).
    // Films stay: they are shared catalog entries, not the member's data.
    @Transactional
    public String deleteAccount(String password) {
        User user = currentUser();
        checkPassword(user, password, "password");
        String photo = user.getImageUrl();
        // Saved AI answers quote the member's reviews and habits, so they go too.
        aiResultRepository.deleteAllOfUser(user.getId());
        // Watches first: their delete finds them through the review rows.
        watchRepository.deleteAllOfUser(user.getId());
        reviewRepository.deleteAllOfUser(user.getId());
        userRepository.delete(user);
        return photo;
    }

    public void deleteAvatarFile(String url) {
        avatarStorage.deleteByUrl(url);
    }

    // A wrong password answers 400 on that field, never 401: the frontend treats a 401 on a signed-in
    // request as "session expired" and signs the member out, which a typo must not do.
    private void checkPassword(User user, String password, String field) {
        if (password == null || !passwordEncoder.matches(password, user.getPassword()))
            throw new FieldValidationException(field, "That password isn't correct.");
    }

    private User currentUser() {
        return userRepository.findByUsername(authService.getCurrentUser())
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Authentication required"));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
