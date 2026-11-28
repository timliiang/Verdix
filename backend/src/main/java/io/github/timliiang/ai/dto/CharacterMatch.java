package io.github.timliiang.ai.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

// GET /api/ai/character-match
public record CharacterMatch(
        String characterName,
        @JsonPropertyDescription("tmdb id of the film the character is from; must be in <ranked_list>")
        long movieTmdbId,
        String tagline,
        List<Trait> sharedTraits,
        RunnerUp runnerUp
) {
    public record Trait(
            String trait,
            @JsonPropertyDescription("The viewing data behind it: a film, tag, habit or stat from the context")
            String evidence
    ) {}

    public record RunnerUp(
            String characterName,
            @JsonPropertyDescription("tmdb id of the film the character is from; must be in <ranked_list>")
            long movieTmdbId,
            String reason
    ) {}
}
