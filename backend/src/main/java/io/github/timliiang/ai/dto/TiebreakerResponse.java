package io.github.timliiang.ai.dto;

// What the client gets back from POST /api/ai/tiebreaker. followUp is null when there isn't one.
public record TiebreakerResponse(String question, String followUp) {}
