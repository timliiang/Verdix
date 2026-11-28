package io.github.timliiang.ai.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

// The model's answer for POST /api/ai/tiebreaker. Internal: the client gets TiebreakerResponse,
// which leaves out differenceTargeted (logged, to see which kinds of question the model reaches for).
public record Tiebreaker(
        @JsonPropertyDescription("One question, under 20 words, that doesn't favour either film")
        String question,
        @JsonPropertyDescription("Optional playful one-liner; empty string for none")
        String followUp,
        @JsonPropertyDescription("Which real difference between the two films the question targets, in a few words")
        String differenceTargeted
) {}
