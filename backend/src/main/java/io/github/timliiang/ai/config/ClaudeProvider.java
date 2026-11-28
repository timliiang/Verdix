package io.github.timliiang.ai.config;

import com.anthropic.models.messages.OutputConfig;
import io.github.timliiang.ai.AiFeature;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;

// Claude, the default vendor.
//
// No temperature: current Claude models (Haiku 5.5, the default here, and Sonnet/Opus 5.5) reject temperature,
// top_p and top_k with a 400. Spring AI only sends temperature when one is set, so leaving it out
// here is enough. The tone comes from the prompt instead.
//
// Effort instead: these models always think before answering, and effort sets how much. LOW keeps
// the playful features and the mid-ranking tiebreaker quick and cheap; MEDIUM (Haiku 5.5's own
// default) for the two that weigh a lot of evidence.
public record ClaudeProvider(ChatClient client, String model) implements AiProvider {

    @Override
    public AiProviderType type() {
        return AiProviderType.ANTHROPIC;
    }

    @Override
    public ChatOptions.Builder<?> optionsFor(AiFeature feature) {
        return AnthropicChatOptions.builder()
                .effort(feature.deepReasoning() ? OutputConfig.Effort.MEDIUM : OutputConfig.Effort.LOW);
    }
}
