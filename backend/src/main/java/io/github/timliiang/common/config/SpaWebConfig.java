package io.github.timliiang.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;

// Serves the built React app from the same server as the API (production Docker image only: the
// Dockerfile copies frontend/dist into classpath:/static/. In dev, Vite serves the frontend and this
// folder is empty, so everything here falls through to a 404 as before).
//
// The React app routes in the browser (react-router), so /movies/550 or /u/alice exist only as
// client-side routes; there is no file by that name. A refresh or a shared link asks the server for
// that path, so unknown non-API paths answer with index.html and the router takes it from there.
//
// Controllers always win over resource handlers, so /api/** endpoints are untouched. Unknown /api/**
// paths and missing files (anything with a dot, like /logo.png) still 404 instead of quietly getting
// the HTML page, which would hide typos and confuse callers expecting JSON or an image.
@Configuration
public class SpaWebConfig implements WebMvcConfigurer {

    private static final String STATIC = "classpath:/static/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Vite names bundles by content hash (index-3f9a1c.js), so a URL's content never changes and
        // the browser may cache it for a year. index.html is NOT cached this way: it must be re-read
        // to pick up the new hashes after each deploy.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(STATIC + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());

        registry.addResourceHandler("/**")
                .addResourceLocations(STATIC)
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource location) throws IOException {
                        // A real file (favicon.svg, movies/poster.png). super also refuses paths
                        // that would climb out of the folder ("../").
                        Resource file = super.getResource(path, location);
                        if (file != null) {
                            return file;
                        }
                        if (path.startsWith("api/") || path.contains(".")) {
                            return null;
                        }
                        return super.getResource("index.html", location);
                    }
                });
    }
}
