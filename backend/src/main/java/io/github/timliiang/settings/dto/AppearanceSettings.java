package io.github.timliiang.settings.dto;

import io.github.timliiang.user.User;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

// Appearance & accessibility, both ways: GET returns it, PUT /api/users/me/preferences takes it.
// The patterns whitelist each choice, so nothing unexpected ever reaches the database or, later,
// a data-* attribute in the page. Mirrors Appearance in frontend/src/lib/appearance.ts.
public record AppearanceSettings(
        @NotNull @Pattern(regexp = "system|light|dark", message = "theme must be system, light or dark")
        String theme,
        @NotNull @Pattern(regexp = "default|large|larger", message = "textSize must be default, large or larger")
        String textSize,
        @NotNull Boolean reduceMotion,
        @NotNull Boolean highContrast
) {
    public static AppearanceSettings from(User u) {
        return new AppearanceSettings(
                u.getTheme() == null ? "system" : u.getTheme(),
                u.getTextSize() == null ? "default" : u.getTextSize(),
                Boolean.TRUE.equals(u.getReduceMotion()),
                Boolean.TRUE.equals(u.getHighContrast()));
    }
}
