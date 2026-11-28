package io.github.timliiang.ai.dto;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.converter.BeanOutputConverter;

import static org.assertj.core.api.Assertions.assertThat;

// The JSON schema Spring AI sends for each answer type (native structured output). A record type
// used in two places turns into a "$ref", which Anthropic rejected outright (a 400 on every call,
// found by a live smoke test of movie night). This catches it at build time instead.
class AiSchemaTest {

    @ParameterizedTest
    @ValueSource(classes = {TasteRoast.class, RankExplanation.class, Tiebreaker.class, MovieNightPick.class, CharacterMatch.class})
    void schemas_areSelfContained_withNoReferences(Class<?> type) {
        String schema = new BeanOutputConverter<>(type).getJsonSchema();

        assertThat(schema).doesNotContain("$ref").doesNotContain("$defs");
    }
}
