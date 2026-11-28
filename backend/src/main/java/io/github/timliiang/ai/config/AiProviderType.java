package io.github.timliiang.ai.config;

// The vendors Verdix can use. The id is Spring AI's own name for each: the value spring.ai.model.chat
// (AI_PROVIDER in .env) takes to switch that vendor on.
public enum AiProviderType {
    ANTHROPIC("anthropic"),
    OPENAI("openai"),
    GEMINI("google-genai"),
    // No vendor configured (spring.ai.model.chat=none): the app runs, AI endpoints answer 503.
    NONE("none");

    private final String id;

    AiProviderType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
