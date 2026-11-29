package io.github.timliiang.ai.controller;

import io.github.timliiang.ai.dto.CharacterMatch;
import io.github.timliiang.ai.dto.TiebreakerResponse;
import io.github.timliiang.ai.exception.AiOutputException;
import io.github.timliiang.ai.exception.AiRateLimitedException;
import io.github.timliiang.ai.exception.AiUnavailableException;
import io.github.timliiang.ai.exception.NotEnoughDataException;
import io.github.timliiang.ai.service.CharacterMatchService;
import io.github.timliiang.ai.service.MovieNightService;
import io.github.timliiang.ai.service.RankExplanationService;
import io.github.timliiang.ai.service.TasteRoastService;
import io.github.timliiang.ai.service.TiebreakerService;
import io.github.timliiang.common.exception.BadRequestException;
import io.github.timliiang.common.exception.ResourceNotFoundException;
import io.github.timliiang.security.JwtAuthFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Request validation and the status code each AI error maps to. The services are mocked; signing
// in is tested with the real filter chain in SecurityEntryPointTest.
@WebMvcTest(controllers = AiController.class, excludeAutoConfiguration = SecurityAutoConfiguration.class)
@AutoConfigureMockMvc(addFilters = false)
class AiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private JwtAuthFilter jwtAuthFilter;
    @MockitoBean private TiebreakerService tiebreakerService;
    @MockitoBean private TasteRoastService tasteRoastService;
    @MockitoBean private RankExplanationService rankExplanationService;
    @MockitoBean private CharacterMatchService characterMatchService;
    @MockitoBean private MovieNightService movieNightService;

    @Test
    void tiebreaker_returnsQuestionAndFollowUpOnly() throws Exception {
        when(tiebreakerService.ask(any())).thenReturn(new TiebreakerResponse("Which would you rewatch?", null));

        mockMvc.perform(post("/api/ai/tiebreaker").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieAId\": 949, \"movieBId\": 550}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("Which would you rewatch?"))
                .andExpect(jsonPath("$.differenceTargeted").doesNotExist());
    }

    @Test
    void tiebreaker_missingOrInvalidIds_is400PerField() throws Exception {
        mockMvc.perform(post("/api/ai/tiebreaker").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieAId\": -1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.movieAId").exists())
                .andExpect(jsonPath("$.movieBId").exists());
        verifyNoInteractions(tiebreakerService);
    }

    @Test
    void movieNight_validatesGroupSizeRuntimeAndMood() throws Exception {
        mockMvc.perform(post("/api/ai/movie-night").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantUserIds\": [1,2,3,4,5,6], \"maxRuntime\": 20, \"mood\": \"" + "x".repeat(81) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.participantUserIds").value("Up to 5 other people"))
                .andExpect(jsonPath("$.maxRuntime").value("At least 60 minutes"))
                .andExpect(jsonPath("$.mood").exists());
        verifyNoInteractions(movieNightService);
    }

    @Test
    void movieNight_yearRangeMustBeInOrder_andInBounds() throws Exception {
        mockMvc.perform(post("/api/ai/movie-night").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromYear\": 2010, \"toYear\": 2000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.yearRangeOrdered").value("The first year must not be after the last"));
        mockMvc.perform(post("/api/ai/movie-night").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromYear\": 1800}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fromYear").value("From 1900 on"));
        verifyNoInteractions(movieNightService);
    }

    @Test
    void movieNight_withSomeoneNotVisible_is403() throws Exception {
        when(movieNightService.pick(any())).thenThrow(new AccessDeniedException("You can only include people you follow."));

        mockMvc.perform(post("/api/ai/movie-night").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantUserIds\": [8]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void tasteRoast_withoutPeriod_is400_andBadPeriod_is400() throws Exception {
        mockMvc.perform(get("/api/ai/taste-roast")).andExpect(status().isBadRequest());

        when(tasteRoastService.roast("2026-13")).thenThrow(new BadRequestException("period must be a month like 2026-10 or a year like 2026"));
        mockMvc.perform(get("/api/ai/taste-roast").param("period", "2026-13"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("period must be a month like 2026-10 or a year like 2026"));
    }

    @Test
    void rankExplanation_forAnUnrankedFilm_is404() throws Exception {
        when(rankExplanationService.explain(949L)).thenThrow(new ResourceNotFoundException("You haven't ranked that film."));

        mockMvc.perform(get("/api/ai/rank-explanation/949")).andExpect(status().isNotFound());
    }

    @Test
    void characterMatch_returnsTheMatch() throws Exception {
        when(characterMatchService.match()).thenReturn(new CharacterMatch("Neil McCauley", 949L, "Cool under pressure.",
                List.of(), new CharacterMatch.RunnerUp("Vincent Hanna", 949L, "Same film.")));

        mockMvc.perform(get("/api/ai/character-match"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.characterName").value("Neil McCauley"))
                .andExpect(jsonPath("$.movieTmdbId").value(949));
    }

    // --- every AI failure maps to a clean status with a member-facing message ---

    @Test
    void notEnoughData_is422() throws Exception {
        when(characterMatchService.match()).thenThrow(new NotEnoughDataException("Rank at least 5 films."));

        mockMvc.perform(get("/api/ai/character-match"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("Rank at least 5 films."));
    }

    @Test
    void rateLimited_is429_withRetryAfterInSeconds() throws Exception {
        when(characterMatchService.match()).thenThrow(new AiRateLimitedException(Duration.ofMillis(90_500)));

        mockMvc.perform(get("/api/ai/character-match"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "91"));
    }

    @Test
    void vendorDown_is503() throws Exception {
        when(characterMatchService.match()).thenThrow(new AiUnavailableException("The AI is unavailable right now. Try again shortly."));

        mockMvc.perform(get("/api/ai/character-match")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void unusableAnswer_is502_withoutTheRawOutput() throws Exception {
        when(characterMatchService.match()).thenThrow(new AiOutputException("We couldn't get a usable answer this time. Try again in a moment."));

        mockMvc.perform(get("/api/ai/character-match"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("We couldn't get a usable answer this time. Try again in a moment."));
    }
}
