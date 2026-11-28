package io.github.timliiang.ai.config;

import io.github.timliiang.ai.AiFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;

// OpenAI. Spring AI's default OpenAI model is gpt-5-mini, a reasoning model that rejects any
// temperature but the default, so temperature is opt-in (app.ai.openai.send-temperature=true) for
// when OPENAI_MODEL names a model that accepts one, such as gpt-4.1.
public record OpenAiProvider(ChatClient client, String model, boolean sendTemperature) implements AiProvider {

    @Override
    public AiProviderType type() {
        return AiProviderType.OPENAI;
    }

    @Override
    public ChatOptions.Builder<?> optionsFor(AiFeature feature) {
        ChatOptions.Builder<?> options = ChatOptions.builder();
        if (sendTemperature) options.temperature(feature.temperature());
        return options;
    }
}
