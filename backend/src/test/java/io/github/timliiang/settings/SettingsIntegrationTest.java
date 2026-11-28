package io.github.timliiang.settings;

import io.github.timliiang.movie.Movie;
import io.github.timliiang.movie.MovieRepository;
import io.github.timliiang.movie.tmdb.TmdbClient;
import io.github.timliiang.review.ReviewFixtures;
import io.github.timliiang.review.ReviewTier;
import io.github.timliiang.review.ReviewWatchRepository;
import io.github.timliiang.review.ReviewRepository;
import io.github.timliiang.security.JwtProvider;
import io.github.timliiang.user.User;
import io.github.timliiang.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Settings end to end: real JWTs, real BCrypt, real H2. The privacy tests read through the other
// endpoints (profiles, film reviews) because that is where a privacy setting has to take effect.
@SpringBootTest(properties = "app.uploads.dir=build/test-uploads")
@AutoConfigureMockMvc
class SettingsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ReviewWatchRepository watchRepository;
    @Autowired private MovieRepository movieRepository;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private BCryptPasswordEncoder passwordEncoder;

    @MockitoBean private TmdbClient tmdbClient;

    private String me;
    private String other;

    @BeforeEach
    void setUp() {
        ReviewFixtures.clear(watchRepository, reviewRepository);
        userRepository.deleteAll();
        movieRepository.deleteAll();
        User critic = user("critic", "critic@example.com");
        user("viewer", "viewer@example.com");
        Movie alien = new Movie();
        alien.setTmdbId(348L);
        alien.setTitle("Alien");
        alien = movieRepository.save(alien);
        ReviewFixtures.save(reviewRepository, watchRepository, critic.getId(), alien.getId(),
                ReviewTier.LIKED, 0, 8.4, "", null);

        me = "Bearer " + jwtProvider.generateToken("critic");
        other = "Bearer " + jwtProvider.generateToken("viewer");
    }

    @Test
    void signedOut_is401() throws Exception {
        mockMvc.perform(get("/api/users/me/settings")).andExpect(status().isUnauthorized());
    }

    @Test
    void settings_includeEmailAndDefaults() throws Exception {
        mockMvc.perform(get("/api/users/me/settings").header("Authorization", me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("critic@example.com"))
                .andExpect(jsonPath("$.appearance.theme").value("system"))
                .andExpect(jsonPath("$.appearance.textSize").value("default"))
                .andExpect(jsonPath("$.privacy.profilePrivate").value(false));
    }

    @Test
    void account_updates_andBlankClears() throws Exception {
        send(put("/api/users/me/account"), me, "{\"displayName\":\"  Tim Liang \",\"bio\":\"Films.\",\"country\":\"CA\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Tim Liang"))
                .andExpect(jsonPath("$.country").value("CA"));
        send(put("/api/users/me/account"), me, "{\"displayName\":\"\",\"bio\":\"\",\"country\":\"\"}")
                .andExpect(jsonPath("$.displayName").doesNotExist())
                .andExpect(jsonPath("$.country").doesNotExist());
        send(put("/api/users/me/account"), me, "{\"country\":\"Canada\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.country").exists());
    }

    @Test
    void email_needsTheRightPassword_andMustBeFree() throws Exception {
        // 400 on the field, not 401: a 401 would sign the member out in the frontend.
        send(put("/api/users/me/email"), me, "{\"email\":\"new@example.com\",\"currentPassword\":\"wrong\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.currentPassword").exists());
        send(put("/api/users/me/email"), me, "{\"email\":\"viewer@example.com\",\"currentPassword\":\"secret1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.email").exists());
        send(put("/api/users/me/email"), me, "{\"email\":\"new@example.com\",\"currentPassword\":\"secret1\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new@example.com"));
    }

    @Test
    void password_changes_andTheNewOneSignsIn() throws Exception {
        send(put("/api/users/me/password"), me, "{\"currentPassword\":\"wrong\",\"newPassword\":\"brandnew1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.currentPassword").exists());
        send(put("/api/users/me/password"), me, "{\"currentPassword\":\"secret1\",\"newPassword\":\"secret1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.newPassword").exists());
        send(put("/api/users/me/password"), me, "{\"currentPassword\":\"secret1\",\"newPassword\":\"brandnew1\"}")
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"critic\",\"password\":\"brandnew1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void preferences_areWhitelisted() throws Exception {
        send(put("/api/users/me/preferences"), me, "{\"theme\":\"dark\",\"textSize\":\"large\",\"reduceMotion\":true,\"highContrast\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme").value("dark"));
        send(put("/api/users/me/preferences"), me, "{\"theme\":\"purple\",\"textSize\":\"large\",\"reduceMotion\":true,\"highContrast\":false}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void privateProfile_hidesDetailsFromOthers_notFromTheOwner() throws Exception {
        send(put("/api/users/me/privacy"), me, "{\"profilePrivate\":true,\"hideFromFilmPages\":false}")
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/profiles/critic").header("Authorization", other))
                .andExpect(jsonPath("$.privateProfile").value(true))
                .andExpect(jsonPath("$.stats").doesNotExist())
                .andExpect(jsonPath("$.genres").isEmpty());
        mockMvc.perform(get("/api/profiles/critic/reviews").header("Authorization", other))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/profiles/critic").header("Authorization", me))
                .andExpect(jsonPath("$.stats.reviewCount").value(1));
        mockMvc.perform(get("/api/profiles/critic/reviews").header("Authorization", me))
                .andExpect(status().isOk());
    }

    @Test
    void hideFromFilmPages_anonymisesForOthers_butNotForTheAuthor() throws Exception {
        send(put("/api/users/me/privacy"), me, "{\"profilePrivate\":false,\"hideFromFilmPages\":true}");

        // Signed out, and signed in as someone else: anonymous.
        mockMvc.perform(get("/api/movies/348/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].score").value(8.4))
                .andExpect(jsonPath("$.content[0].username").doesNotExist());
        mockMvc.perform(get("/api/movies/348/reviews").header("Authorization", other))
                .andExpect(jsonPath("$.content[0].username").doesNotExist());
        // The author still sees it as their own.
        mockMvc.perform(get("/api/movies/348/reviews").header("Authorization", me))
                .andExpect(jsonPath("$.content[0].username").value("critic"));
    }

    @Test
    void export_hasReviews_andNeverThePasswordHash() throws Exception {
        mockMvc.perform(get("/api/users/me/export").header("Authorization", me))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(jsonPath("$.account.email").value("critic@example.com"))
                .andExpect(jsonPath("$.reviews[0].review.title").value("Alien"))
                .andExpect(jsonPath("$.reviews[0].watches[0].viewingNumber").value(1))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    @Test
    void deleteAccount_needsThePassword_thenRemovesUserAndReviews() throws Exception {
        send(delete("/api/users/me"), me, "{\"password\":\"wrong\"}")
                .andExpect(status().isBadRequest());
        assertThat(userRepository.findByUsername("critic")).isPresent();

        send(delete("/api/users/me"), me, "{\"password\":\"secret1\"}")
                .andExpect(status().isNoContent());
        assertThat(userRepository.findByUsername("critic")).isEmpty();
        assertThat(reviewRepository.count()).isZero();
        assertThat(watchRepository.count()).isZero();
        assertThat(movieRepository.count()).isEqualTo(1);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        return mockMvc.perform(request.header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private User user(String username, String email) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("secret1"));
        return userRepository.save(u);
    }
}
