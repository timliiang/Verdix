package io.github.timliiang.settings.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// PUT /api/users/me/account: the General tab's profile fields. All optional; blank clears a field.
// The sizes match the columns, so a too-long value is a clear 400 instead of a database error.
public record AccountUpdateRequest(
        @Size(max = 50, message = "Display name can be at most 50 characters")
        String displayName,
        @Size(max = 255, message = "Bio can be at most 255 characters")
        String bio,
        // Two capital letters (ISO 3166-1 alpha-2), or null/blank for "detect automatically".
        @Pattern(regexp = "^$|[A-Z]{2}", message = "Choose a country from the list")
        String country
) {}
