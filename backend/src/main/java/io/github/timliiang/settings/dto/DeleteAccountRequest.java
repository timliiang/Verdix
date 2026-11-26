package io.github.timliiang.settings.dto;

import jakarta.validation.constraints.NotBlank;

// DELETE /api/users/me. The password confirms it really is the member, not someone at their
// unlocked screen: deleting cannot be undone.
public record DeleteAccountRequest(@NotBlank(message = "Enter your password to confirm") String password) {}
