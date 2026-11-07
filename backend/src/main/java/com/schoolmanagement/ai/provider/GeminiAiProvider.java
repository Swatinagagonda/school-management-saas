package com.schoolmanagement.ai.provider;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Google Gemini, over its REST API ({@code generateContent}). The key goes
 * in the {@code x-goog-api-key} header, never in the address, so it does
 * not end up in any log of addresses.
 *
 * <p>Gemini's free tier may use requests to improve Google's products. That
 * is why only school-wide wording and masked marks are ever sent: see
 * {@link com.schoolmanagement.ai.AiRequestGuard}.
 */
public class GeminiAiProvider implements AiProvider {

    public static final String NAME = "gemini";
    public static final String DEFAULT_MODEL = "gemini-2.5-flash";
    public static final String DEFAULT_FAST_MODEL = "gemini-2.5-flash-lite";

    private final RestClient http;
    private final String model;
    private final String fastModel;

    public GeminiAiProvider(RestClient.Builder builder, String baseUrl, String apiKey, String model, String fastModel) {
        this.http = builder.baseUrl(baseUrl).defaultHeader("x-goog-api-key", apiKey).build();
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
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", request.user())))),
                "generationConfig", Map.of("maxOutputTokens", request.maxOutputTokens(), "temperature", 0.6));
        JsonNode answer;
        try {
            answer = http.post()
                    .uri("/v1beta/models/{model}:generateContent", chosen)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            HttpStatusCode status = e.getStatusCode();
            AiProviderException.Kind kind = status.value() == 429 || status.value() == 503
                    ? AiProviderException.Kind.BUSY : AiProviderException.Kind.FAILED;
            throw new AiProviderException(kind, "Gemini answered " + status.value(), e);
        } catch (RestClientException e) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "Gemini could not be reached", e);
        }
        return new AiReply(textOf(answer), chosen);
    }

    /** The answer's text, or why there is none. Package-private for the tests. */
    static String textOf(JsonNode answer) {
        if (answer == null) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "Gemini sent no body", null);
        }
        JsonNode blocked = answer.path("promptFeedback").path("blockReason");
        if (!blocked.isMissingNode() && !blocked.isNull()) {
            throw new AiProviderException(AiProviderException.Kind.REFUSED, "Gemini blocked the prompt: " + blocked.asString(), null);
        }
        JsonNode candidate = answer.path("candidates").path(0);
        String finish = candidate.path("finishReason").asString("");
        if ("SAFETY".equals(finish) || "PROHIBITED_CONTENT".equals(finish) || "RECITATION".equals(finish)) {
            throw new AiProviderException(AiProviderException.Kind.REFUSED, "Gemini stopped: " + finish, null);
        }
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asString(""));
            }
        }
        if (text.isEmpty()) {
            throw new AiProviderException(AiProviderException.Kind.FAILED, "Gemini sent no text (" + finish + ")", null);
        }
        return text.toString().trim();
    }
}
