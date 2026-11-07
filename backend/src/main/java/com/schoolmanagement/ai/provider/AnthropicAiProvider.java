package com.schoolmanagement.ai.provider;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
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

import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Anthropic's Claude, through the official Java SDK.
 *
 * <p>Short writing jobs, so effort is low: quick and cheap. Where the model
 * accepts it, the server-side fallback is on, so a request one model declines
 * can be answered by another without this code knowing the list.
 */
public class AnthropicAiProvider implements AiProvider {

    public static final String NAME = "anthropic";
    public static final String DEFAULT_MODEL = "claude-sonnet-5-5";
    public static final String DEFAULT_FAST_MODEL = "claude-haiku-5-5";

    /** Models that take {@code fallbacks: "default"} on the Claude API. */
    private static final Set<String> FALLBACK_MODELS = Set.of(
            "claude-sonnet-5-5", "claude-opus-5-5", "claude-opus-5", "claude-fable-5-1");

    private final AnthropicClient client;
    private final String model;
    private final String fastModel;

    public AnthropicAiProvider(String apiKey, String model, String fastModel, Duration timeout) {
        this.client = AnthropicOkHttpClient.builder().apiKey(apiKey).timeout(timeout).maxRetries(2).build();
        this.model = model == null || model.isBlank() ? DEFAULT_MODEL : model.trim();
        this.fastModel = fastModel == null || fastModel.isBlank() ? DEFAULT_FAST_MODEL : fastModel.trim();
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean external() {
        return true;
    }

    @Override
    public String modelFor(AiRequest request) {
        return request.fast() ? fastModel : model;
    }

    @Override
    public AiReply complete(AiRequest request) {
        String chosen = modelFor(request);
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(chosen)
                // Room for the model's own thinking as well as the answer.
                .maxTokens(Math.max(4000L, request.maxOutputTokens() * 4L))
                .system(request.system())
                .addUserMessage(request.user())
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build());
        if (FALLBACK_MODELS.contains(chosen)) {
            params.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacks(BetaFallbacksParam.ofDefault());
        }
        BetaMessage message;
        try {
            message = client.beta().messages().create(params.build());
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
        return new AiReply(text, chosen);
    }
}
