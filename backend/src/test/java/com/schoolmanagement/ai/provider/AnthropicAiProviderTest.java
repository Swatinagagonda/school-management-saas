package com.schoolmanagement.ai.provider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** One reused connection per school key, not a new one per question (owner, 2026-11-28). Nothing is sent. */
@DisplayName("Anthropic provider")
class AnthropicAiProviderTest {

    @Test
    @DisplayName("the same key reuses its client; another key gets its own; the default model is claude-opus-5-5")
    void reusesClientPerKey() {
        AnthropicAiProvider provider = new AnthropicAiProvider("", Duration.ofSeconds(5));
        var first = provider.clientFor("sk-ant-test-aaaaaaaaaaaaaaaaaaaa");
        assertThat(provider.clientFor("sk-ant-test-aaaaaaaaaaaaaaaaaaaa")).isSameAs(first);
        assertThat(provider.clientFor("sk-ant-test-bbbbbbbbbbbbbbbbbbbb")).isNotSameAs(first);
        assertThat(provider.model()).isEqualTo("claude-opus-5-5");
    }
}
