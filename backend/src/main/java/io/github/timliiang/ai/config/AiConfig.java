package io.github.timliiang.ai.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Builds the AiProvider for whichever vendor is switched on.
//
// Two layers decide the vendor:
//   1. spring.ai.model.chat (AI_PROVIDER in .env; "anthropic" unless set) tells Spring AI's
//      auto-configuration which ChatModel bean to create. Every vendor's starter is on the
//      classpath, but only the named one activates; the others create nothing and need no key.
//   2. This class looks at the ChatModel that came out and wraps it in the matching AiProvider.
// So the property is the single switch, and nothing here repeats it.
//
// Model ids, max tokens and timeouts are Spring AI's own properties (application.properties), so
// they live with each vendor's other settings, and the ChatModel already carries them.
@Slf4j
@Configuration
public class AiConfig {

    @Bean
    public AiProvider aiProvider(ObjectProvider<ChatModel> chatModels,
                                 @Value("${app.ai.openai.send-temperature:false}") boolean openAiSendsTemperature) {
        ChatModel chatModel = chatModels.getIfUnique();
        AiProvider provider = switch (chatModel) {
            case null -> new UnconfiguredProvider();
            case AnthropicChatModel m -> new ClaudeProvider(clientFor(m), modelOf(m));
            case OpenAiChatModel m -> new OpenAiProvider(clientFor(m), modelOf(m), openAiSendsTemperature);
            case GoogleGenAiChatModel m -> new GeminiProvider(clientFor(m), modelOf(m));
            default -> throw new IllegalStateException(
                    "Unsupported AI vendor " + chatModel.getClass().getSimpleName() + "; add an AiProvider for it");
        };
        log.info("AI provider: {}", provider.identity());
        return provider;
    }

    // ChatClient is Spring AI's fluent front end over a ChatModel (prompt().system().user()...).
    // One per app: it is immutable and thread-safe; per-request settings go on each call.
    private static ChatClient clientFor(ChatModel model) {
        return ChatClient.builder(model).build();
    }

    private static String modelOf(ChatModel model) {
        String name = model.getOptions().getModel();
        return name != null ? name : "default";
    }
}
