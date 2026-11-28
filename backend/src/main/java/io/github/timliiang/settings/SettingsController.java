package io.github.timliiang.settings;

import io.github.timliiang.settings.dto.AccountUpdateRequest;
import io.github.timliiang.settings.dto.AppearanceSettings;
import io.github.timliiang.settings.dto.DeleteAccountRequest;
import io.github.timliiang.settings.dto.EmailChangeRequest;
import io.github.timliiang.settings.dto.PasswordChangeRequest;
import io.github.timliiang.settings.dto.PrivacySettings;
import io.github.timliiang.settings.dto.SettingsResponse;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// The /settings page's endpoints. Signed-in only (not in SecurityConfig's permitAll list), and
// every one acts on "me", the token's member.
//
// One endpoint per settings section rather than one big PATCH: each section saves on its own, so
// a mistake in the email form can never block saving the theme, and each has its own rules (only
// some need the current password).
@RestController
@AllArgsConstructor
@RequestMapping("/api/users/me")
public class SettingsController {

    private final SettingsService settingsService;

    @GetMapping("/settings")
    public ResponseEntity<SettingsResponse> get() {
        return ResponseEntity.ok(settingsService.get());
    }

    @PutMapping("/account")
    public ResponseEntity<SettingsResponse> updateAccount(@Valid @RequestBody AccountUpdateRequest request) {
        return ResponseEntity.ok(settingsService.updateAccount(request));
    }

    @PutMapping("/email")
    public ResponseEntity<SettingsResponse> changeEmail(@Valid @RequestBody EmailChangeRequest request) {
        return ResponseEntity.ok(settingsService.changeEmail(request));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request) {
        settingsService.changePassword(request);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/preferences")
    public ResponseEntity<AppearanceSettings> updateAppearance(@Valid @RequestBody AppearanceSettings request) {
        return ResponseEntity.ok(settingsService.updateAppearance(request));
    }

    @PutMapping("/privacy")
    public ResponseEntity<PrivacySettings> updatePrivacy(@Valid @RequestBody PrivacySettings request) {
        return ResponseEntity.ok(settingsService.updatePrivacy(request));
    }

    // GET /api/users/me/export. Content-Disposition: attachment tells the browser this is a file to
    // save (verdix-data.json), not a page to show.
    @GetMapping("/export")
    public ResponseEntity<Map<String, Object>> export() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("verdix-data.json").build().toString())
                .body(settingsService.export());
    }

    // DELETE /api/users/me with { "password": "..." }. 204, after which the token names a member who
    // no longer exists; the frontend signs out. The photo file goes only once the deletion has
    // committed: deleteAccount's transaction has ended by the time it returns here.
    @DeleteMapping
    public ResponseEntity<Void> deleteAccount(@Valid @RequestBody DeleteAccountRequest request) {
        String photo = settingsService.deleteAccount(request.password());
        settingsService.deleteAvatarFile(photo);
        return ResponseEntity.noContent().build();
    }
}
