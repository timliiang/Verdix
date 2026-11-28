package io.github.timliiang.ai.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

// The model's answer for POST /api/ai/movie-night. Internal: MovieNightService checks every id
// against the candidate pool and returns MovieNightResponse, with titles and posters filled in.
//
// Backups have their own record even though it matches Pick field for field. With native
// structured output, a type used twice becomes a "$ref" to a shared "$defs" entry in the JSON
// schema, and Anthropic rejected that schema ("Reference to non-existent definition"). One type
// per position keeps the schema flat; the JSON the model writes is identical.
public record MovieNightPick(Pick pick, List<PersonPitch> pitches, List<Backup> backups) {

    public record Pick(
            @JsonPropertyDescription("A tmdb id from the <candidates> list")
            long tmdbId,
            String reason
    ) {}

    public record Backup(
            @JsonPropertyDescription("A tmdb id from the <candidates> list")
            long tmdbId,
            String reason
    ) {}

    public record PersonPitch(
            @JsonPropertyDescription("Exactly as given in the participant's name attribute")
            String participantName,
            String pitch,
            @JsonPropertyDescription("A risk drawn from their bottom picks, or an empty string if none")
            String riskNote
    ) {}
}
