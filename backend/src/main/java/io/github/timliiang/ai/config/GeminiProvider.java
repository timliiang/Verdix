package io.github.timliiang.ai.config;

import io.github.timliiang.ai.AiFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;

// Google Gemini (Spring AI's "google-genai" module). Gemini models accept temperature, so each
// feature's value is sent as written in AiFeature.
public record GeminiProvider(ChatClient client, String model) implements AiProvider {

    @Override
    public AiProviderType type() {
        return AiProviderType.GEMINI;
    }

    @Override
    public ChatOptions.Builder<?> optionsFor(AiFeature feature) {
        return ChatOptions.builder().temperature(feature.temperature());
    }
}
