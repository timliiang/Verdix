package io.github.timliiang.settings.dto;

import io.github.timliiang.user.User;

import java.time.LocalDateTime;

// Everything the settings page shows, for the signed-in member only. Unlike UserResponse (which
// /api/users/{id} hands to anyone), this includes the email: it is only ever returned to its owner.
public record SettingsResponse(
        String username,
        String email,
        String displayName,
        String bio,
        String imageUrl,
        String country,
        LocalDateTime memberSince,
        AppearanceSettings appearance,
        PrivacySettings privacy
) {
    public static SettingsResponse from(User u) {
        return new SettingsResponse(u.getUsername(), u.getEmail(), u.getDisplayName(), u.getBio(),
                u.getImageUrl(), u.getCountry(), u.getCreatedAt(),
                AppearanceSettings.from(u), PrivacySettings.from(u));
    }
}
