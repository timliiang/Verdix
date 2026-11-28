package io.github.timliiang.profile;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Profiles end to end: real JWTs through the security chain, real H2, so the filter JPQL, the
// element-collection joins and the aggregate queries all actually run.
@SpringBootTest(properties = "app.uploads.dir=build/test-uploads")
@AutoConfigureMockMvc
class ProfileIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private MovieRepository movieRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ReviewWatchRepository watchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JwtProvider jwtProvider;

    @MockitoBean private TmdbClient tmdbClient;

    private String criticToken;
    private String viewerToken;
    private Movie alien;

    // The critic's ranked list:
    //   Alien       1979  LIKED #1  10.0  Horror, Science Fiction
    //   Brazil      1985  FINE  #1   5.0  Comedy, Science Fiction
    //   Heat        1995  LIKED #2   6.7  Crime
    // The viewer has none, and is who reads the critic's profile.
    @BeforeEach
    void setUp() {
        ReviewFixtures.clear(watchRepository, reviewRepository);
        userRepository.deleteAll();
        movieRepository.deleteAll();

        User critic = user("critic");
        user("viewer");
        alien = movie(348L, "Alien", 1979, "Horror", "Science Fiction");
        Movie brazil = movie(68L, "Brazil", 1985, "Comedy", "Science Fiction");
        Movie heat = movie(949L, "Heat", 1995, "Crime");
        review(critic, alien, ReviewTier.LIKED, 0, 10.0);
        review(critic, brazil, ReviewTier.FINE, 0, 5.0);
        review(critic, heat, ReviewTier.LIKED, 1, 6.7);

        criticToken = "Bearer " + jwtProvider.generateToken("critic");
        viewerToken = "Bearer " + jwtProvider.generateToken("viewer");
    }

    @Test
    void signedOut_is401() throws Exception {
        mockMvc.perform(get("/api/profiles/critic")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/profiles/critic/reviews")).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownMember_is404() throws Exception {
        mockMvc.perform(get("/api/profiles/nobody").header("Authorization", viewerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void profile_hasStatsAndFilterOptions_andNoPrivateFields() throws Exception {
        mockMvc.perform(get("/api/profiles/critic").header("Authorization", viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("critic"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.stats.reviewCount").value(3))
                .andExpect(jsonPath("$.stats.averageRating", closeTo(21.7 / 3, 1e-9)))
                .andExpect(jsonPath("$.stats.topGenre").value("Science Fiction"))
                .andExpect(jsonPath("$.favourite").doesNotExist())
                .andExpect(jsonPath("$.genres[*].genre", contains("Comedy", "Crime", "Horror", "Science Fiction")))
                .andExpect(jsonPath("$.genres[3].count").value(2))
                .andExpect(jsonPath("$.decades", contains(1990, 1980, 1970)));
    }

    @Test
    void emptyProfile_hasNullAverageAndNoTopGenre() throws Exception {
        mockMvc.perform(get("/api/profiles/viewer").header("Authorization", viewerToken))
                .andExpect(jsonPath("$.stats.reviewCount").value(0))
                .andExpect(jsonPath("$.stats.averageRating").doesNotExist())
                .andExpect(jsonPath("$.stats.topGenre").doesNotExist());
    }

    @Test
    void reviews_filterByGenreTierAndDecade() throws Exception {
        expectTitles("", "Alien", "Heat", "Brazil");
        expectTitles("genre=Science Fiction", "Alien", "Brazil");
        expectTitles("tier=liked", "Alien", "Heat");
        expectTitles("tier=FINE", "Brazil");
        expectTitles("tier=disliked");
        expectTitles("decade=1980", "Brazil");
        expectTitles("genre=Science Fiction&tier=LIKED", "Alien");
        expectTitles("genre=Crime&decade=1970");
    }

    @Test
    void reviews_badFilters_are400() throws Exception {
        expectBadRequest("tier=loved");
        expectBadRequest("decade=1995");
        expectBadRequest("sort=userId");
    }

    @Test
    void favourite_mustBeReviewed_andShowsOnProfile() throws Exception {
        // Never reviewed by the critic: refused.
        movie(1L, "Unseen", 2001, "Drama");
        mockMvc.perform(put("/api/users/me/favourite").header("Authorization", criticToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tmdbId\":1}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/users/me/favourite").header("Authorization", criticToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tmdbId\":348}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/profiles/critic").header("Authorization", viewerToken))
                .andExpect(jsonPath("$.favourite.title").value("Alien"))
                .andExpect(jsonPath("$.favourite.score").value(10.0));
    }

    @Test
    void deletingTheFavouritesReview_unpinsIt() throws Exception {
        mockMvc.perform(put("/api/users/me/favourite").header("Authorization", criticToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"tmdbId\":348}"));
        Long reviewId = reviewRepository.findByUserIdAndMovieId(
                userRepository.findByUsername("critic").orElseThrow().getId(), alien.getId()).orElseThrow().getId();

        mockMvc.perform(delete("/api/reviews/" + reviewId).header("Authorization", criticToken))
                .andExpect(status().isNoContent());
        assertThat(userRepository.findByUsername("critic").orElseThrow().getFavouriteMovieId()).isNull();
    }

    @Test
    void avatar_isReencodedToA512Square_andServedWithoutAToken() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "me.png", "image/png", png(900, 600));
        MvcResult result = mockMvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/users/me/avatar")
                        .file(file).header("Authorization", criticToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl", startsWith("/api/uploads/avatars/")))
                .andReturn();
        String url = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.imageUrl");

        // No Authorization header: an <img> tag can't send one.
        byte[] served = mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(served));
        assertThat(image.getWidth()).isEqualTo(512);
        assertThat(image.getHeight()).isEqualTo(512);
    }

    @Test
    void avatar_rejectsNonImages_evenWithAnImageContentType() throws Exception {
        MockMultipartFile fake = new MockMultipartFile("file", "x.png", "image/png", "<html>hi</html>".getBytes());
        mockMvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/users/me/avatar")
                        .file(fake).header("Authorization", criticToken))
                .andExpect(status().isBadRequest());
    }

    private void expectTitles(String query, String... titles) throws Exception {
        mockMvc.perform(get("/api/profiles/critic/reviews?" + query).header("Authorization", viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(titles.length))
                // contains() needs at least one item, so "no results" is checked separately.
                .andExpect(titles.length == 0
                        ? jsonPath("$.content").isEmpty()
                        : jsonPath("$.content[*].title", contains(titles)));
    }

    private void expectBadRequest(String query) throws Exception {
        mockMvc.perform(get("/api/profiles/critic/reviews?" + query).header("Authorization", viewerToken))
                .andExpect(status().isBadRequest());
    }

    private static byte[] png(int w, int h) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }

    private User user(String username) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(username + "@example.com");
        u.setPassword("x");
        return userRepository.save(u);
    }

    private Movie movie(Long tmdbId, String title, int year, String... genres) {
        Movie m = new Movie();
        m.setTmdbId(tmdbId);
        m.setTitle(title);
        m.setReleaseYear(year);
        m.setGenres(new java.util.ArrayList<>(List.of(genres)));
        return movieRepository.save(m);
    }

    private void review(User user, Movie movie, ReviewTier tier, int position, double score) {
        ReviewFixtures.save(reviewRepository, watchRepository, user.getId(), movie.getId(), tier, position, score, "", null);
    }
}
