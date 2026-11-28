package io.github.timliiang.review;

import io.github.timliiang.review.dto.ReviewCreateRequest;
import io.github.timliiang.review.dto.ReviewDetailResponse;
import io.github.timliiang.review.dto.ReviewResponse;
import io.github.timliiang.review.dto.RewatchRequest;
import io.github.timliiang.review.dto.WatchInput;
import io.github.timliiang.review.dto.WatchResponse;
import io.github.timliiang.common.exception.ConflictException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.security.JwtAuthFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ReviewController.class,
        excludeAutoConfiguration = SecurityAutoConfiguration.class)
@AutoConfigureMockMvc(addFilters = false)
public class ReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private JwtAuthFilter jwtAuthFilter;

    @MockitoBean
    private ReviewService reviewService;

    private static final WatchInput WATCH =
            new WatchInput(1, LocalDate.of(2026, 7, 2), "netflix", null, "text", List.of("funny"));

    // POST /api/reviews
    @Test
    void create_shouldReturn201OnSuccess() throws Exception {
        ReviewCreateRequest request = new ReviewCreateRequest(11L, ReviewTier.LIKED, 0, WATCH);
        when(reviewService.createReview(any())).thenReturn(buildDetail());

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tier").value("LIKED"))
                .andExpect(jsonPath("$.score").value(8.4))
                .andExpect(jsonPath("$.watches[0].platform").value("netflix"));
    }

    @Test
    void create_shouldReturn400WithoutATier() throws Exception {
        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tmdbId": 11, "position": 0, "watch": {}}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.tier").exists());
        verify(reviewService, never()).createReview(any());
    }

    // Nested validation: the field key carries the path ("watch.reviewText"); the frontend strips it.
    @Test
    void create_shouldReturn400ForAnOverlongReview() throws Exception {
        WatchInput tooLong = new WatchInput(1, null, null, null, "x".repeat(1001), null);
        ReviewCreateRequest request = new ReviewCreateRequest(11L, ReviewTier.FINE, 0, tooLong);

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['watch.reviewText']").exists());
    }

    @Test
    void create_shouldReturn400ForAnUnknownTier() throws Exception {
        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tmdbId": 11, "tier": "LOVED", "position": 0, "watch": {}}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_shouldAcceptAnEmptyWatch() throws Exception {
        when(reviewService.createReview(any())).thenReturn(buildDetail());

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tmdbId": 11, "tier": "FINE", "position": 0, "watch": {}}"""))
                .andExpect(status().isCreated());
    }

    @Test
    void create_shouldReturn409WhenAlreadyReviewed() throws Exception {
        ReviewCreateRequest request = new ReviewCreateRequest(11L, ReviewTier.LIKED, 0, WATCH);
        when(reviewService.createReview(any()))
                .thenThrow(new ConflictException("You've already reviewed this film. Edit your review instead."));

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").exists());
    }

    // GET /api/reviews/mine?tmdbId=
    @Test
    void getMine_shouldReturn200WithReview() throws Exception {
        when(reviewService.findMine(11L)).thenReturn(Optional.of(buildDetail()));

        mockMvc.perform(get("/api/reviews/mine").param("tmdbId", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overallRank").value(3))
                .andExpect(jsonPath("$.watchCount").value(1));
    }

    @Test
    void getMine_shouldReturn204WhenNotReviewed() throws Exception {
        when(reviewService.findMine(11L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/reviews/mine").param("tmdbId", "11"))
                .andExpect(status().isNoContent());
    }

    // GET /api/reviews/user/{userId}
    @Test
    void getReviews_shouldReturn200OnSuccess() throws Exception {
        Page<ReviewResponse> page = new PageImpl<>(List.of(buildSummary()));
        Pageable pageable = PageRequest.of(0, 10);

        when(reviewService.findByUserId(1L, pageable)).thenReturn(page);

        mockMvc.perform(get("/api/reviews/user/1")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].score").value(8.4))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    // GET /api/reviews/movie/{movieId}
    @Test
    void getReviewsByMovie_shouldReturn200OnSuccess() throws Exception {
        Page<ReviewResponse> page = new PageImpl<>(List.of(buildSummary()));
        Pageable pageable = PageRequest.of(0, 10);

        when(reviewService.findByMovieId(11L, pageable)).thenReturn(page);

        mockMvc.perform(get("/api/reviews/movie/11")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].tier").value("LIKED"));
    }

    // PUT /api/reviews/{id}
    @Test
    void updateReview_shouldReturn200OnSuccess() throws Exception {
        when(reviewService.updateReview(eq(1L), any())).thenReturn(buildDetail());

        mockMvc.perform(put("/api/reviews/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(WATCH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(8.4));
    }

    @Test
    void updateReview_shouldReturn400ForTooManyTags() throws Exception {
        WatchInput tooMany = new WatchInput(null, null, null, null, "", List.of("a", "b", "c", "d", "e", "f"));

        mockMvc.perform(put("/api/reviews/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tooMany)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.tags").exists());
    }

    @Test
    void updateReview_shouldReturn403WhenInvalidAuthorization() throws Exception {
        when(reviewService.updateReview(eq(1L), any()))
                .thenThrow(new AccessDeniedException("You are not authorized to perform this action."));

        mockMvc.perform(put("/api/reviews/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(WATCH)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You are not authorized to perform this action."));
    }

    @Test
    void updateReview_shouldReturn404WhenInvalidId() throws Exception {
        when(reviewService.updateReview(eq(1L), any()))
                .thenThrow(new ResourceNotFoundException("Review with id 1 not found"));

        mockMvc.perform(put("/api/reviews/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(WATCH)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Review with id 1 not found"));
    }

    // POST /api/reviews/{id}/rewatch
    @Test
    void rewatch_shouldReturn200WithTheNewRank() throws Exception {
        RewatchRequest request = new RewatchRequest(ReviewTier.LIKED, 2, WATCH);
        when(reviewService.rewatch(eq(1L), any())).thenReturn(buildDetail());

        mockMvc.perform(post("/api/reviews/1/rewatch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tierRank").value(2));
    }

    @Test
    void rewatch_shouldReturn400ForANegativePosition() throws Exception {
        RewatchRequest request = new RewatchRequest(ReviewTier.LIKED, -1, WATCH);

        mockMvc.perform(post("/api/reviews/1/rewatch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.position").exists());
        verify(reviewService, never()).rewatch(any(), any());
    }

    // DELETE /api/reviews/{id}
    @Test
    void deleteReview_shouldReturn204OnSuccess() throws Exception {
        mockMvc.perform(delete("/api/reviews/1"))
                .andExpect(status().isNoContent());

        verify(reviewService).deleteReview(1L);
    }

    @Test
    void deleteReview_shouldReturn403WhenInvalidAuthorization() throws Exception {
        doThrow(new AccessDeniedException("You are not authorized to perform this action."))
                .when(reviewService).deleteReview(eq(1L));

        mockMvc.perform(delete("/api/reviews/1"))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteReview_shouldReturn404WhenInvalidId() throws Exception {
        doThrow(new ResourceNotFoundException("Review with id 1 not found"))
                .when(reviewService).deleteReview(eq(1L));

        mockMvc.perform(delete("/api/reviews/1"))
                .andExpect(status().isNotFound());
    }

    private ReviewResponse buildSummary() {
        return new ReviewResponse(1L, 1L, 11L, ReviewTier.LIKED, 8.4, 1,
                LocalDateTime.of(2026, 6, 27, 12, 0));
    }

    private ReviewDetailResponse buildDetail() {
        WatchResponse watch = new WatchResponse(5L, 1, LocalDate.of(2026, 7, 2), "netflix", null, "text",
                List.of("funny"), LocalDateTime.of(2026, 6, 27, 12, 0));
        return new ReviewDetailResponse(1L, 11L, ReviewTier.LIKED, 8.4, 2, 3, 3, 10, 1,
                List.of(watch), LocalDateTime.of(2026, 6, 27, 12, 0));
    }

}
