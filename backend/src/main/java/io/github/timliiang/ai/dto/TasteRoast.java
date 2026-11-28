package io.github.timliiang.ai.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

// GET /api/ai/taste-roast: the model's answer, returned to the client as is once validated.
//
// The descriptions travel to the model inside the JSON schema (native structured output), so they
// work as per-field instructions right where the model fills the field in.
public record TasteRoast(
        List<Slide> slides,
        @JsonPropertyDescription("A short 'viewer persona' title, the same one the last slide reveals")
        String personaTitle,
        @JsonPropertyDescription("One line justifying the persona from their data")
        String personaReason
) {
    public record Slide(
            @JsonPropertyDescription("Punchy headline, at most 8 words")
            String headline,
            @JsonPropertyDescription("At most 25 words")
            String body,
            @JsonPropertyDescription("The exact stat or film from the context this slide is about, e.g. 'top genre: Drama: 6 of 9 films (67%)'")
            String referencedStat
    ) {}
}
