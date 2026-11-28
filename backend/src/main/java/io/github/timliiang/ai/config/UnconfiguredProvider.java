package io.github.timliiang.ai.config;

import io.github.timliiang.ai.AiFeature;
import io.github.timliiang.ai.exception.AiUnavailableException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;

// Stands in when no vendor is switched on (spring.ai.model.chat=none, as in the tests, or a
// deployment without an AI key). The rest of the app starts and works; only an AI request fails,
// with a clean 503, at the moment it actually needs a model. A "null object" rather than a missing
// bean, so no caller has to check for null.
public record UnconfiguredProvider() implements AiProvider {

    @Override
    public AiProviderType type() {
        return AiProviderType.NONE;
    }

    @Override
    public String model() {
        return "none";
    }

    @Override
    public ChatClient client() {
        throw new AiUnavailableException("AI features aren't set up on this server yet.");
    }

    @Override
    public ChatOptions.Builder<?> optionsFor(AiFeature feature) {
        return ChatOptions.builder();
    }
}
