package io.github.timliiang.profile;

import io.github.timliiang.profile.dto.FavouriteRequest;
import io.github.timliiang.user.dto.UserResponse;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

// The signed-in member's own profile edits. "me" comes from the token, so these can only ever
// change the caller's profile. PUT, not POST: each sets the one photo / one favourite, and sending
// the same request twice leaves the same result (idempotent).
@RestController
@AllArgsConstructor
@RequestMapping("/api/users/me")
public class MyProfileController {

    private final ProfileService profileService;

    // PUT /api/users/me/avatar, multipart/form-data with one part named "file". Replaces any
    // previous photo. 400 if it isn't a readable JPEG/PNG; 413 over the size limit.
    @PutMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserResponse> updateAvatar(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(profileService.updateAvatar(file));
    }

    @DeleteMapping("/avatar")
    public ResponseEntity<Void> removeAvatar() {
        profileService.removeAvatar();
        return ResponseEntity.noContent().build();
    }

    // PUT /api/users/me/favourite { "tmdbId": 550 }. 400 unless the member has reviewed that film.
    @PutMapping("/favourite")
    public ResponseEntity<Void> setFavourite(@Valid @RequestBody FavouriteRequest request) {
        profileService.setFavourite(request.tmdbId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/favourite")
    public ResponseEntity<Void> clearFavourite() {
        profileService.clearFavourite();
        return ResponseEntity.noContent().build();
    }
}
