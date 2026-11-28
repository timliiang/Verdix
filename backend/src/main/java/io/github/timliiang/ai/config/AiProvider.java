package io.github.timliiang.ai.config;

import io.github.timliiang.ai.AiFeature;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;

// The one place that knows which AI vendor is answering. Everything else (the feature services, the
// gateway, the cache) talks to this interface and never imports a vendor class.
//
// Why an interface on top of Spring AI, which is already vendor-neutral? Spring AI unifies the
// *call* (ChatClient works the same against any ChatModel), but not each vendor's rules about
// *options*: Claude rejects temperature and has effort instead; OpenAI's reasoning models reject
// temperature too; Gemini accepts it. Each implementation turns the same AiFeature into the options
// its vendor accepts. Adding a vendor means one new class here and one branch in AiConfig.
public interface AiProvider {

    // Which vendor, for logs and the cache identity.
    AiProviderType type();

    // The model id in use ("claude-haiku-5-5"). Part of the cache identity, so switching model
    // regenerates results rather than serving one model's answer as another's.
    String model();

    // The client to send prompts through. Throws AiUnavailableException when no vendor is set up.
    ChatClient client();

    // Per-request options for a feature, layered by Spring AI on top of the model's defaults
    // (application.properties), so only what differs per feature goes here.
    ChatOptions.Builder<?> optionsFor(AiFeature feature);

    // Whether to send the output's JSON schema as an API-level constraint (the vendor then returns
    // JSON of exactly that shape) rather than as instructions appended to the prompt.
    default boolean nativeStructuredOutput() {
        return true;
    }

    // "anthropic/claude-haiku-5-5": stable text naming the vendor and model, hashed into cache keys.
    default String identity() {
        return type().id() + "/" + model();
    }
}
