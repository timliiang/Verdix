package io.github.timliiang.review;

import io.github.timliiang.movie.Movie;
import io.github.timliiang.movie.MovieRepository;
import io.github.timliiang.movie.tmdb.TmdbClient;
import io.github.timliiang.security.JwtProvider;
import io.github.timliiang.user.User;
import io.github.timliiang.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The member's own list end to end: real security chain (a real JWT), real H2 database, so the
// JPQL joins, the latest-watch subquery, the tag converter inside constructor expressions and every
// MyReviewSort order are actually executed, not just mocked. That is exactly the kind of thing that
// compiles fine and fails at runtime.
@SpringBootTest
@AutoConfigureMockMvc
class MyReviewsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private MovieRepository movieRepository;
    @Autowired private ReviewRepository reviewRepository;
    @Autowired private ReviewWatchRepository watchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JwtProvider jwtProvider;

    // Same mock set as MovieDetailIntegrationTest, so Spring reuses one cached test context.
    @MockitoBean private TmdbClient tmdbClient;

    private String token;
    private Movie heat;

    // The critic's ranked list, reviews inserted in this order (so createdAt and id ascend):
    //   LIKED #2  Alien       6.7  watched 2026-01-10
    //   FINE  #1  brazil      5.0  no watched date      (lower-case on purpose: title sort must ignore case)
    //   LIKED #1  Casablanca 10.0  watched 2026-03-01
    // Someone else also reviewed Alien; that review must never appear. Heat is stored but unreviewed.
    @BeforeEach
    void setUp() {
        ReviewFixtures.clear(watchRepository, reviewRepository);
        movieRepository.deleteAll();
        userRepository.deleteAll();

        User critic = user("critic");
        User other = user("someoneelse");
        Movie alien = movie(348L, "Alien", 1979);
        Movie brazil = movie(68L, "brazil", 1985);
        Movie casablanca = movie(289L, "Casablanca", 1942);
        heat = movie(949L, "Heat", 1995);

        review(critic, alien, ReviewTier.LIKED, 1, 6.7, LocalDate.of(2026, 1, 10));
        review(critic, brazil, ReviewTier.FINE, 0, 5.0, null);
        review(critic, casablanca, ReviewTier.LIKED, 0, 10.0, LocalDate.of(2026, 3, 1));
        review(other, alien, ReviewTier.DISLIKED, 0, 1.7, null);

        token = "Bearer " + jwtProvider.generateToken("critic");
    }

    @Test
    void signedOut_is401() throws Exception {
        mockMvc.perform(get("/api/users/me/reviews")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "LIKED")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/reviews/1/rewatch").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void default_isTheRankedList_andOnlyMine() throws Exception {
        mockMvc.perform(get("/api/users/me/reviews").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].title", contains("Casablanca", "Alien", "brazil")))
                .andExpect(jsonPath("$.content[0].tmdbId").value(289))
                .andExpect(jsonPath("$.content[0].tier").value("LIKED"))
                .andExpect(jsonPath("$.content[0].score").value(10.0))
                .andExpect(jsonPath("$.content[0].watchCount").value(1))
                .andExpect(jsonPath("$.content[0].releaseYear").value(1942))
                .andExpect(jsonPath("$.content[0].posterPath").value("/289.jpg"))
                .andExpect(jsonPath("$.content[0].watchedWith").doesNotExist());
    }

    // Neighbours in a big tier can round to the same score; the stored position still decides.
    @Test
    void equalScores_keepTheMembersOrder() throws Exception {
        Review casablanca = reviewRepository.findAll().stream().filter(r -> r.getTierPosition() == 0 && r.getTier() == ReviewTier.LIKED).findFirst().orElseThrow();
        Review alien = reviewRepository.findAll().stream().filter(r -> r.getTierPosition() == 1 && r.getTier() == ReviewTier.LIKED).findFirst().orElseThrow();
        casablanca.setScore(9.0);
        alien.setScore(9.0);
        reviewRepository.save(casablanca);
        reviewRepository.save(alien);

        expectOrder("rating-desc", "Casablanca", "Alien", "brazil");
        expectOrder("rating-asc", "brazil", "Alien", "Casablanca");
    }

    @Test
    void lowestRatedFirst() throws Exception {
        expectOrder("rating-asc", "brazil", "Alien", "Casablanca");
    }

    @Test
    void newestAndOldest() throws Exception {
        expectOrder("newest", "Casablanca", "brazil", "Alien");
        expectOrder("oldest", "Alien", "brazil", "Casablanca");
    }

    @Test
    void recentlyWatched_putsUndatedLast() throws Exception {
        expectOrder("watched", "Casablanca", "Alien", "brazil");
    }

    @Test
    void title_ignoresCase() throws Exception {
        // Case-sensitive would give Alien, Casablanca, brazil (upper case sorts before lower).
        expectOrder("title", "Alien", "brazil", "Casablanca");
    }

    @Test
    void paging_neitherRepeatsNorSkips() throws Exception {
        mockMvc.perform(get("/api/users/me/reviews").param("size", "2").header("Authorization", token))
                .andExpect(jsonPath("$.content[*].title", contains("Casablanca", "Alien")));
        mockMvc.perform(get("/api/users/me/reviews").param("size", "2").param("page", "1").header("Authorization", token))
                .andExpect(jsonPath("$.content[*].title", contains("brazil")));
    }

    @Test
    void unknownSort_is400() throws Exception {
        mockMvc.perform(get("/api/users/me/reviews").param("sort", "userId").header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rankings_listOneTierBestFirst() throws Exception {
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "LIKED").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Casablanca", "Alien")))
                .andExpect(jsonPath("$[1].score").value(6.7));
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "DISLIKED").header("Authorization", token))
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "loved").header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    // The whole life of a review through the real API: rank it, edit it, rewatch it into another
    // tier, delete it. After each step the other films' scores must have moved with it.
    @Test
    void rankEditRewatchDelete_keepsTheListConsistent() throws Exception {
        // Liked it; the head-to-heads put it between Casablanca and Alien.
        MvcResult created = mockMvc.perform(post("/api/reviews").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tmdbId": 949, "tier": "LIKED", "position": 1,
                                 "watch": {"viewingNumber": 2, "platform": "theater", "watchedWith": "Sam",
                                           "reviewText": "Diner scene!", "tags": ["edge-of-seat"]}}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(8.4))
                .andExpect(jsonPath("$.tierRank").value(2))
                .andExpect(jsonPath("$.overallRank").value(2))
                .andExpect(jsonPath("$.rankedCount").value(4))
                .andExpect(jsonPath("$.watchCount").value(2))
                .andExpect(jsonPath("$.watches[0].watchedWith").value("Sam"))
                .andReturn();
        long id = Long.parseLong(created.getResponse().getContentAsString().replaceAll("^\\{\"id\":(\\d+).*", "$1"));

        mockMvc.perform(get("/api/users/me/rankings").param("tier", "LIKED").header("Authorization", token))
                .andExpect(jsonPath("$[*].title", contains("Casablanca", "Heat", "Alien")))
                .andExpect(jsonPath("$[*].score", contains(10.0, 8.4, 6.7)));
        // The public film page shows the watch, without who they watched with.
        mockMvc.perform(get("/api/movies/949/reviews"))
                .andExpect(jsonPath("$.content[0].tier").value("LIKED"))
                .andExpect(jsonPath("$.content[0].platform").value("theater"))
                .andExpect(jsonPath("$.content[0].tags[0]").value("edge-of-seat"))
                .andExpect(jsonPath("$.content[0].watchCount").value(2))
                .andExpect(jsonPath("$.content[0].watchedWith").doesNotExist());

        // Edit: the words change, the rank doesn't.
        mockMvc.perform(put("/api/reviews/" + id).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reviewText": "The diner scene!", "platform": "theater"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(8.4))
                .andExpect(jsonPath("$.watches.length()").value(1))
                .andExpect(jsonPath("$.watches[0].reviewText").value("The diner scene!"))
                .andExpect(jsonPath("$.watches[0].viewingNumber").value(2));

        // Re-review: third watch, and it fell to "fine", above brazil.
        mockMvc.perform(post("/api/reviews/" + id + "/rewatch").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tier": "FINE", "position": 0, "watch": {"reviewText": "Long."}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tier").value("FINE"))
                .andExpect(jsonPath("$.score").value(6.6))
                .andExpect(jsonPath("$.watchCount").value(3))
                .andExpect(jsonPath("$.watches[*].viewingNumber", contains(3, 2)))
                .andExpect(jsonPath("$.overallRank").value(3));
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "LIKED").header("Authorization", token))
                .andExpect(jsonPath("$[*].score", contains(10.0, 6.7)));
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "FINE").header("Authorization", token))
                .andExpect(jsonPath("$[*].title", contains("Heat", "brazil")))
                .andExpect(jsonPath("$[*].score", contains(6.6, 3.4)));
        // Lists show the latest watch.
        mockMvc.perform(get("/api/users/me/reviews").header("Authorization", token))
                .andExpect(jsonPath("$.content[*].title", contains("Casablanca", "Alien", "Heat", "brazil")))
                .andExpect(jsonPath("$.content[2].reviewText").value("Long."))
                .andExpect(jsonPath("$.content[2].watchCount").value(3));

        // Delete: watches go with it, and brazil is FINE's only film again.
        mockMvc.perform(delete("/api/reviews/" + id).header("Authorization", token))
                .andExpect(status().isNoContent());
        assertThat(watchRepository.findByReviewIdOrderByViewingNumberDesc(id)).isEmpty();
        mockMvc.perform(get("/api/users/me/rankings").param("tier", "FINE").header("Authorization", token))
                .andExpect(jsonPath("$[*].score", contains(5.0)));
    }

    @Test
    void reviewingTheSameFilmTwice_is409() throws Exception {
        mockMvc.perform(post("/api/reviews").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tmdbId": 348, "tier": "FINE", "position": 0, "watch": {}}"""))
                .andExpect(status().isConflict());
    }

    private void expectOrder(String sort, String... titles) throws Exception {
        mockMvc.perform(get("/api/users/me/reviews").param("sort", sort).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains(titles)));
    }

    private User user(String username) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(username + "@example.com");
        u.setPassword("x");
        return userRepository.save(u);
    }

    private Movie movie(Long tmdbId, String title, int year) {
        Movie m = new Movie();
        m.setTmdbId(tmdbId);
        m.setTitle(title);
        m.setReleaseYear(year);
        m.setPosterPath("/" + tmdbId + ".jpg");
        return movieRepository.save(m);
    }

    private void review(User user, Movie movie, ReviewTier tier, int position, double score, LocalDate watched) {
        ReviewFixtures.save(reviewRepository, watchRepository, user.getId(), movie.getId(), tier, position, score, "", watched);
    }
}
