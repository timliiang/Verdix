package io.github.timliiang.settings.dto;

import io.github.timliiang.user.User;
import jakarta.validation.constraints.NotNull;

// Privacy, both ways (GET and PUT /api/users/me/privacy).
//   profilePrivate      other members see only your name and photo on /u/you, not your reviews
//   hideFromFilmPages   your reviews show on film pages as "A Verdix member", no name or photo
public record PrivacySettings(@NotNull Boolean profilePrivate, @NotNull Boolean hideFromFilmPages) {
    public static PrivacySettings from(User u) {
        return new PrivacySettings(u.isProfilePrivate(), u.isHiddenFromFilmPages());
    }
}
