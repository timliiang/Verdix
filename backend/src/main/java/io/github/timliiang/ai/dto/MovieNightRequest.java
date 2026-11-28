package io.github.timliiang.ai.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

// POST /api/ai/movie-night. The requester is always in the group; participantUserIds are the
// others (it may be empty, or omitted, for a solo pick). Five others at most: past six people, one
// film can't fit everyone, and the prompt grows by ~20 lines per person.
public record MovieNightRequest(
        @Size(max = 5, message = "Up to 5 other people")
        List<@NotNull @Positive Long> participantUserIds,
        @Min(value = 60, message = "At least 60 minutes")
        @Max(value = 300, message = "At most 300 minutes")
        Integer maxRuntime,
        @Size(max = 80, message = "Keep the mood under 80 characters")
        String mood
) {}
