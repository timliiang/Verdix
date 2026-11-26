package io.github.timliiang.settings.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// PUT /api/users/me/password.
// Max 72: BCrypt only reads a password's first 72 bytes and silently ignores the rest, so a longer
// one would look accepted while part of it did nothing. Saying so up front is the honest limit.
// Min 6 matches registration (RegisterRequest); raise both together.
public record PasswordChangeRequest(
        @NotBlank(message = "Enter your current password")
        String currentPassword,
        @NotBlank(message = "Enter a new password")
        @Size(min = 6, max = 72, message = "Password must be 6 to 72 characters")
        String newPassword
) {}
