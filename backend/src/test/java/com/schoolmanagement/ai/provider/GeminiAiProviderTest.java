package com.schoolmanagement.ai.provider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reading Gemini's answers, without calling Gemini. */
@DisplayName("Gemini answers")
class GeminiAiProviderTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    @DisplayName("the text parts are joined, and thought parts left out")
    void text() {
        var answer = json.readTree("""
                {"candidates":[{"content":{"parts":[{"text":"thinking","thought":true},{"text":"Dear parents, "},{"text":"school is closed."}]},
                 "finishReason":"STOP"}]}""");
        assertThat(GeminiAiProvider.textOf(answer)).isEqualTo("Dear parents, school is closed.");
    }

    @Test
    @DisplayName("a blocked prompt or a safety stop is a refusal")
    void refused() {
        assertThatThrownBy(() -> GeminiAiProvider.textOf(json.readTree("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}")))
                .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.kind()).isEqualTo(AiProviderException.Kind.REFUSED));
        assertThatThrownBy(() -> GeminiAiProvider.textOf(json.readTree("{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}")))
                .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.kind()).isEqualTo(AiProviderException.Kind.REFUSED));
    }

    @Test
    @DisplayName("an answer with no text is a failure")
    void empty() {
        assertThatThrownBy(() -> GeminiAiProvider.textOf(json.readTree("{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}")))
                .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.kind()).isEqualTo(AiProviderException.Kind.FAILED));
    }

    @Test
    @DisplayName("blank model names fall back to the defaults")
    void defaults() {
        var provider = new GeminiAiProvider(org.springframework.web.client.RestClient.builder(), "http://localhost", "k", " ", null);
        assertThat(provider.modelFor(new AiRequest("s", "u", false, 100, null))).isEqualTo(GeminiAiProvider.DEFAULT_MODEL);
        assertThat(provider.modelFor(new AiRequest("s", "u", true, 100, null))).isEqualTo(GeminiAiProvider.DEFAULT_FAST_MODEL);
    }
}
