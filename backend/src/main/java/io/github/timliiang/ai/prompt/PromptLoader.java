package io.github.timliiang.ai.prompt;

import io.github.timliiang.ai.AiFeature;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

// Loads the system prompts from src/main/resources/prompts/ once, at startup.
//
// Why files rather than Java strings: prompts are product copy that gets tuned often, and a diff
// of a .st file reads like a diff of prose. Why at startup: a missing or misnamed file fails the
// boot (and the tests) instead of the first member who taps the button.
//
// Each feature's system prompt is shared-rules.st followed by its own file, so the rules every
// feature must obey (grounding, treating reviews as data, JSON only) are written exactly once.
//
// The .st extension is Spring AI's StringTemplate format. These files have no {placeholders}:
// everything that varies per member goes in the user message (PromptContextBuilder), which keeps
// the system prompt identical across requests. That also means no member text is ever rendered
// as a template, so a "{" in a review can't break anything.
@Component
public class PromptLoader {

    private final Map<AiFeature, String> systemPrompts = new EnumMap<>(AiFeature.class);

    public PromptLoader(ResourceLoader resources) {
        String shared = read(resources, "shared-rules");
        for (AiFeature feature : AiFeature.values()) {
            systemPrompts.put(feature, shared + "\n" + read(resources, feature.promptName()));
        }
    }

    public String systemPrompt(AiFeature feature) {
        return systemPrompts.get(feature);
    }

    private static String read(ResourceLoader resources, String name) {
        String path = "classpath:prompts/" + name + ".st";
        try {
            return resources.getResource(path).getContentAsString(StandardCharsets.UTF_8).strip() + "\n";
        } catch (IOException e) {
            throw new UncheckedIOException("Missing prompt file " + path, e);
        }
    }
}
