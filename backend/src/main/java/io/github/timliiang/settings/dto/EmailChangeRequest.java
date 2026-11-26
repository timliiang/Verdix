package io.github.timliiang.settings.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// PUT /api/users/me/email. The current password is required: whoever controls the email can reset
// the account, so changing it is as sensitive as changing the password (a borrowed, unlocked laptop
// must not be enough).
public record EmailChangeRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Must be a valid email address")
        @Size(max = 254, message = "Email can be at most 254 characters")
        String email,
        @NotBlank(message = "Enter your current password")
        String currentPassword
) {}
