package io.github.timliiang.ai.controller;

import io.github.timliiang.ai.dto.CharacterMatch;
import io.github.timliiang.ai.dto.MovieNightRequest;
import io.github.timliiang.ai.dto.MovieNightResponse;
import io.github.timliiang.ai.dto.RankExplanation;
import io.github.timliiang.ai.dto.TasteRoast;
import io.github.timliiang.ai.dto.TiebreakerRequest;
import io.github.timliiang.ai.dto.TiebreakerResponse;
import io.github.timliiang.ai.service.CharacterMatchService;
import io.github.timliiang.ai.service.MovieNightService;
import io.github.timliiang.ai.service.RankExplanationService;
import io.github.timliiang.ai.service.TasteRoastService;
import io.github.timliiang.ai.service.TiebreakerService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.*;

// The AI features. All signed-in only (SecurityConfig): every answer is about the caller's own
// list, and each call costs money, so an anonymous caller gets a 401 before any work is done.
//
// Thin by design: each method hands its input to one service. Who the caller is comes from
// AuthService inside the services, never from the request, so no request can ask about someone
// else's list. Film ids are TMDB ids, like every other film endpoint.
@RestController
@RequestMapping("/api/ai")
@AllArgsConstructor
public class AiController {

    private final TiebreakerService tiebreakerService;
    private final TasteRoastService tasteRoastService;
    private final RankExplanationService rankExplanationService;
    private final CharacterMatchService characterMatchService;
    private final MovieNightService movieNightService;

    // ?period=2026-10 (a month) or ?period=2026 (a year).
    @GetMapping("/taste-roast")
    public TasteRoast tasteRoast(@RequestParam String period) {
        return tasteRoastService.roast(period);
    }

    @GetMapping("/rank-explanation/{movieId}")
    public RankExplanation rankExplanation(@PathVariable Long movieId) {
        return rankExplanationService.explain(movieId);
    }

    @PostMapping("/tiebreaker")
    public TiebreakerResponse tiebreaker(@Valid @RequestBody TiebreakerRequest request) {
        return tiebreakerService.ask(request);
    }

    @PostMapping("/movie-night")
    public MovieNightResponse movieNight(@Valid @RequestBody MovieNightRequest request) {
        return movieNightService.pick(request);
    }

    @GetMapping("/character-match")
    public CharacterMatch characterMatch() {
        return characterMatchService.match();
    }
}
