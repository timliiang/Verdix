package io.github.timliiang.ai;

// The five AI features, and the per-feature knobs every provider reads (see config/AiProvider).
//
// temperature: how adventurous the wording should be (higher = more playful). Only providers whose
// models accept it send it: current Claude models reject sampling parameters outright, and so do
// OpenAI's reasoning models (the gpt-5 family), so for those the prompt carries the tone instead.
//
// deepReasoning: whether the task benefits from more thinking before answering. Claude maps it to
// its "effort" setting (LOW / MEDIUM). A quick question mid-ranking should come back fast; picking
// one film for a group from 40 candidates deserves more care.
public enum AiFeature {

    TIEBREAKER("tiebreaker", 0.7, false),
    TASTE_ROAST("taste-roast", 0.9, false),
    RANK_EXPLANATION("rank-explanation", 0.4, true),
    CHARACTER_MATCH("character-match", 0.8, false),
    MOVIE_NIGHT("movie-night", 0.6, true);

    private final String promptName;
    private final double temperature;
    private final boolean deepReasoning;

    AiFeature(String promptName, double temperature, boolean deepReasoning) {
        this.promptName = promptName;
        this.temperature = temperature;
        this.deepReasoning = deepReasoning;
    }

    // The file under resources/prompts/ holding this feature's instructions, without ".st".
    public String promptName() {
        return promptName;
    }

    public double temperature() {
        return temperature;
    }

    public boolean deepReasoning() {
        return deepReasoning;
    }
}
