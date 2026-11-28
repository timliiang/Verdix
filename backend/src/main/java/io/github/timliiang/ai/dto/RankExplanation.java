package io.github.timliiang.ai.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

// GET /api/ai/rank-explanation/{movieId}
public record RankExplanation(
        @JsonPropertyDescription("One or two sentences, second person")
        String summary,
        List<Reason> reasons,
        @JsonPropertyDescription("One broader taste pattern this ranking reveals, or an empty string if the data doesn't support one")
        String tastePattern,
        Confidence confidence
) {
    public record Reason(
            String reason,
            @JsonPropertyDescription("The concrete evidence from the context: a neighbouring film, a tag, a review phrase or a stat")
            String evidence
    ) {}

    public enum Confidence { LOW, MEDIUM, HIGH }
}
