package io.github.timliiang.security;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import lombok.AllArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@AllArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final CustomUserDetailsService userDetailsService;
    private final BCryptPasswordEncoder passwordEncoder;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("" +
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        // The public /movies catalog and film pages. GET only, and these paths only:
                        // GET /api/movies/{id} (which writes to the movies table) and writing reviews
                        // stay signed-in. "*" matches exactly one path segment (the TMDB id).
                        .requestMatchers(HttpMethod.GET,
                                "/api/movies/discover",
                                "/api/movies/search",
                                "/api/movies/genres",
                                "/api/movies/*/details",
                                "/api/movies/*/reviews").permitAll()
                        // Profile pictures. An <img src> can't send a bearer token, so these must be
                        // readable without one; see AvatarWebConfig. GET only: uploading stays
                        // signed-in (PUT /api/users/me/avatar). Profiles themselves are signed-in.
                        .requestMatchers(HttpMethod.GET, "/api/uploads/avatars/**").permitAll()
                        // AI features: signed-in only. anyRequest() below already covers this; it is
                        // spelled out because these calls cost money, so the rule must not quietly
                        // change if someone later widens a permitAll above.
                        .requestMatchers("/api/ai/**").authenticated()
                        // The React app itself (index.html, /assets/*.js, and client-side routes like
                        // /movies or /u/alice; see SpaWebConfig). The page shell must load before the
                        // user can even reach the login form, and it holds no data: every member-only
                        // thing it shows comes from /api/**, which the rules above still guard.
                        // GET only, and never under /api/, so no API route can slip through here.
                        .requestMatchers(frontendFiles()).permitAll()
                        .anyRequest().authenticated())
                // No token, or an expired/forged one, on a protected route: answer 401, not the
                // default 403, so the client knows to sign in again rather than give up.
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthFilter,
                        UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // GET anything outside /api/**.
    private static RequestMatcher frontendFiles() {
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        return new AndRequestMatcher(
                paths.matcher(HttpMethod.GET, "/**"),
                new NegatedRequestMatcher(paths.matcher("/api/**")));
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public OpenAPI customOpenAPI() {
        final String securitySchemeName = "bearerToken";
        return new OpenAPI()
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName))
                .components(new Components()
                        .addSecuritySchemes(securitySchemeName,
                                new SecurityScheme()
                                        .name(securitySchemeName)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")));
    }
}
