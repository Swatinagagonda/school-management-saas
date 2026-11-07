package com.schoolmanagement.ai.provider;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Locale;

/**
 * The switch: {@code app.ai.provider} ({@code AI_PROVIDER} in .env) is
 * {@code simulated} (the default: free, nothing leaves this computer),
 * {@code gemini} or {@code anthropic}. Changing it is an edit to .env and a
 * restart; the model names come from AI_MODEL and AI_MODEL_FAST.
 *
 * <p>A real provider without a key, or a name nobody knows, stops the
 * application at startup rather than leaving a school with a button that
 * never works and nobody knowing why.
 */
@Configuration
public class AiProviderConfig {

    @Bean
    AiProvider aiProvider(@Value("${app.ai.provider:simulated}") String name,
                          @Value("${app.ai.api-key:}") String apiKey,
                          @Value("${app.ai.model:}") String model,
                          @Value("${app.ai.model-fast:}") String fastModel,
                          @Value("${app.ai.timeout:PT40S}") Duration timeout,
                          @Value("${app.ai.gemini-base-url:https://generativelanguage.googleapis.com}") String geminiBaseUrl) {
        String chosen = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (!chosen.equals(SimulatedAiProvider.NAME) && (apiKey == null || apiKey.isBlank())) {
            if (chosen.equals(GeminiAiProvider.NAME) || chosen.equals(AnthropicAiProvider.NAME)) {
                throw new IllegalStateException("AI_PROVIDER is '%s' but AI_API_KEY is empty. Put the key in .env, "
                        .formatted(chosen) + "or set AI_PROVIDER=simulated.");
            }
        }
        return switch (chosen) {
            case SimulatedAiProvider.NAME -> new SimulatedAiProvider();
            case GeminiAiProvider.NAME -> new GeminiAiProvider(
                    RestClient.builder().requestFactory(requestFactory(timeout)), geminiBaseUrl, apiKey.trim(), model, fastModel);
            case AnthropicAiProvider.NAME -> new AnthropicAiProvider(apiKey.trim(), model, fastModel, timeout);
            default -> throw new IllegalStateException(
                    "No AI provider called '%s'. Set AI_PROVIDER to simulated, gemini or anthropic.".formatted(name));
        };
    }

    private static org.springframework.http.client.SimpleClientHttpRequestFactory requestFactory(Duration timeout) {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(timeout);
        return factory;
    }
}
