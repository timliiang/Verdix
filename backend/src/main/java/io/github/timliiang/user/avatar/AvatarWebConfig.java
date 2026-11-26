package io.github.timliiang.user.avatar;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

// Serves the avatar folder as static files: GET /api/uploads/avatars/<uuid>.jpg. Spring's resource
// handler does the file serving properly (Content-Type from the extension, Last-Modified, 304s,
// Range) and refuses paths that would escape the folder.
//
// Readable without a token (see SecurityConfig): an <img src> can't send an Authorization header,
// so an authenticated image URL simply wouldn't load. Avatars already show beside reviews on the
// public film pages, and the names are random UUIDs, so nothing is exposed that isn't already.
//
// Cached for a year as immutable: a new upload always gets a new file name (AvatarStorage), so the
// content behind a URL never changes and the browser never needs to ask again.
//
// Reads app.uploads.dir itself rather than injecting AvatarStorage: see AvatarStorage.directoryFor.
@Configuration
public class AvatarWebConfig implements WebMvcConfigurer {

    private final String uploadsDir;

    public AvatarWebConfig(@Value("${app.uploads.dir:uploads}") String uploadsDir) {
        this.uploadsDir = uploadsDir;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(AvatarStorage.URL_PREFIX + "**")
                .addResourceLocations(folderLocation())
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

    // The location must end in "/" or Spring treats it as a file, not a folder, and every lookup
    // misses. Path.toUri() adds one only if the folder already exists, so make it unconditional.
    private String folderLocation() {
        String uri = AvatarStorage.directoryFor(uploadsDir).toUri().toString();
        return uri.endsWith("/") ? uri : uri + "/";
    }
}
