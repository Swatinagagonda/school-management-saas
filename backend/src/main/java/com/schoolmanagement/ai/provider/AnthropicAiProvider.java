package com.schoolmanagement.ai.provider;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaFallbacksParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Anthropic's Claude, through the official Java SDK, with the school's own key.
 *
 * <p>Short writing jobs, so effort is low: quick and cheap. The server-side
 * fallback is on, so a request the model declines can be answered by another
 * without this code knowing the list. Anthropic's API does not train on
 * requests, which matters because the student helper is used by children.
 * The model can be changed with AI_MODEL.
 */
@Component
public class AnthropicAiProvider implements AiProvider {

    public static final String DEFAULT_MODEL = "claude-opus-5-5";

    /** Models that take {@code fallbacks: "default"} on the Claude API. */
    private static final Set<String> FALLBACK_MODELS = Set.of(
            "claude-sonnet-5-5", "claude-opus-5-5", "claude-opus-5", "claude-fable-5-1");

    /** More schools than this with a saved key on one server is far beyond what is planned. */
    private static final int MAX_CLIENTS = 1000;

    private final String model;
    private final Duration timeout;
    private final Map<String, AnthropicClient> clients = new ConcurrentHashMap<>();

    public AnthropicAiProvider(@Value("${app.ai.model:}") String model,
                               @Value("${app.ai.timeout:PT40S}") Duration timeout) {
        this.model = model == null || model.isBlank() ? DEFAULT_MODEL : model.trim();
        this.timeout = timeout;
    }

    public String model() {
        return model;
    }

    /**
     * One client per school key, kept and reused (owner, 2026-11-28): opening a new connection for every question
     * does not scale to thousands of students. The map is keyed by a hash of the key, never the key itself. When a
     * key is replaced the old client stays until the map is full, then all are closed and the map starts again.
     */
    AnthropicClient clientFor(String apiKey) {
        String id = hash(apiKey);
        AnthropicClient existing = clients.get(id);
        if (existing != null) {
            return existing;
        }
        synchronized (clients) {
            if (clients.size() >= MAX_CLIENTS) {
                clients.values().forEach(AnthropicClient::close);
                clients.clear();
            }
            return clients.computeIfAbsent(id, k ->
                    AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(timeout).maxRetries(2).build());
        }
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public AiReply complete(AiRequest request, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "No key saved", null);
        }
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                // Room for the model's own thinking as well as the answer.
                .maxTokens(Math.max(4000L, request.maxOutputTokens() * 4L))
                .system(request.system())
                .addUserMessage(request.user())
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build());
        if (FALLBACK_MODELS.contains(model)) {
            params.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacks(BetaFallbacksParam.ofDefault());
        }
        AnthropicClient client = clientFor(apiKey);
        BetaMessage message;
        try {
            message = client.beta().messages().create(params.build());
        } catch (UnauthorizedException | PermissionDeniedException e) {
            throw new AiProviderException(AiProviderException.Kind.BAD_KEY, "Anthropic refused the key", e);
        } catch (RateLimitException e) {
            throw new AiProviderException(AiProviderException.Kind.BUSY, "Anthropic rate limit", e);
        } catch (InternalServerException e) {
            throw new AiProviderException(AiProviderException.Kind.BUSY, "Anthropic busy or down: " + e.statusCode(), e);
        } catch (AnthropicServiceException e) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "Anthropic answered " + e.statusCode(), e);
        } catch (AnthropicIoException e) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "Anthropic could not be reached", e);
        }
        if (message.stopReason().filter(BetaStopReason.REFUSAL::equals).isPresent()) {
            throw new AiProviderException(AiProviderException.Kind.REFUSED, "Anthropic declined", null);
        }
        String text = message.content().stream()
                .flatMap((BetaContentBlock block) -> block.text().stream())
                .map(block -> block.text())
                .collect(Collectors.joining())
                .trim();
        if (text.isEmpty()) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "Anthropic sent no text", null);
        }
        return new AiReply(text, model);
    }
}
