package com.studybloom.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.common.AppProperties;
import com.studybloom.common.RateLimiterService;
import com.studybloom.common.StudyBloomException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class AiModelGateway {

    private static final Logger log = LoggerFactory.getLogger(AiModelGateway.class);

    public record AiResponse(String text, String provider, String modelId, boolean fallbackUsed) {}

    public record AiAttempt(Optional<AiResponse> response, String failureCode, String failureDetail) {
        public boolean isSuccess() {
            return response != null && response.isPresent();
        }
    }

    private final AppProperties properties;
    private final ObjectProvider<ChatModel> ollamaChatModel;
    private final ObjectMapper objectMapper;
    private final RateLimiterService rateLimiter;
    private final AiUsageTracker usageTracker;
    private final RestClient geminiRestClient;

    public AiModelGateway(
            AppProperties properties,
            ObjectProvider<ChatModel> ollamaChatModel,
            ObjectMapper objectMapper,
            RateLimiterService rateLimiter,
            AiUsageTracker usageTracker
    ) {
        this.properties = properties;
        this.ollamaChatModel = ollamaChatModel;
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
        this.usageTracker = usageTracker;

        int timeoutSec = properties.ai() != null && properties.ai().timeoutSeconds() > 0
                ? properties.ai().timeoutSeconds()
                : 45;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSec));

        this.geminiRestClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(factory)
                .build();
    }

    public boolean isGeminiConfigured() {
        if (properties.ai() == null || properties.ai().geminiApiKey() == null) {
            return false;
        }
        String key = properties.ai().geminiApiKey().trim();
        return !key.isBlank() && !key.startsWith("your_") && !key.equalsIgnoreCase("disabled");
    }

    public boolean isAnyModelConfigured() {
        return isGeminiConfigured()
                || (properties.ai() != null && properties.ai().ollamaEnabled() && ollamaChatModel.getIfAvailable() != null);
    }

    public Optional<AiResponse> generate(
            UUID userId,
            String taskType,
            String systemPrompt,
            String userPrompt,
            boolean expectJson
    ) {
        return generateAttempt(userId, taskType, systemPrompt, userPrompt, expectJson).response();
    }

    public AiAttempt generateAttempt(
            UUID userId,
            String taskType,
            String systemPrompt,
            String userPrompt,
            boolean expectJson
    ) {
        rateLimiter.checkLimit("ai:" + userId, 30, Duration.ofMinutes(5));

        String failureCode = "AI_UNCONFIGURED";
        String failureDetail = "Gemini API credentials are not configured on the backend.";

        if (isGeminiConfigured()) {
            String model = properties.ai().geminiModel() != null && !properties.ai().geminiModel().isBlank()
                    ? properties.ai().geminiModel().trim()
                    : "gemini-2.5-flash";
            long start = System.currentTimeMillis();
            try {
                String text = callGeminiWithRetry(model, systemPrompt, userPrompt, expectJson);
                usageTracker.record(userId, taskType, "GEMINI", model,
                        System.currentTimeMillis() - start, true, null);
                return new AiAttempt(Optional.of(new AiResponse(text, "GEMINI", model, false)), null, null);
            } catch (RestClientResponseException ex) {
                int status = ex.getStatusCode().value();
                log.warn("Gemini HTTP {} for task {}: {}", status, taskType, ex.getStatusText());
                usageTracker.record(userId, taskType, "GEMINI", model,
                        System.currentTimeMillis() - start, false, "HTTP_" + status);
                if (status == 429) {
                    failureCode = "AI_RATE_LIMITED";
                    failureDetail = "Gemini rate limit reached temporarily. Please wait a moment and try again.";
                } else if (status == 401 || status == 403) {
                    failureCode = "AI_AUTH_ERROR";
                    failureDetail = "Gemini API key was rejected by Google AI. Verify GEMINI_API_KEY configuration.";
                } else {
                    failureCode = "AI_UNAVAILABLE";
                    failureDetail = "Gemini returned HTTP " + status + " while generating a response.";
                }
            } catch (Exception ex) {
                log.warn("Gemini call failed for task {}: {}", taskType, ex.getMessage());
                usageTracker.record(userId, taskType, "GEMINI", model,
                        System.currentTimeMillis() - start, false, ex.getClass().getSimpleName());
                failureCode = "AI_UNAVAILABLE";
                failureDetail = "The AI service did not respond in time. Please try again in a moment.";
            }
        }

        ChatModel ollama = ollamaChatModel.getIfAvailable();
        if (properties.ai() != null && properties.ai().ollamaEnabled() && ollama != null) {
            long start = System.currentTimeMillis();
            try {
                String combined = systemPrompt + "\n\n" + userPrompt;
                String reply = ollama.call(combined);
                usageTracker.record(userId, taskType, "OLLAMA", "gemma3:4b",
                        System.currentTimeMillis() - start, true, null);
                return new AiAttempt(Optional.of(new AiResponse(reply, "OLLAMA", "gemma3:4b", false)), null, null);
            } catch (Exception ex) {
                log.warn("Ollama fallback failed for task {}: {}", taskType, ex.getMessage());
                usageTracker.record(userId, taskType, "OLLAMA", "gemma3:4b",
                        System.currentTimeMillis() - start, false, ex.getClass().getSimpleName());
                failureCode = "AI_UNAVAILABLE";
                failureDetail = "Both Gemini and the local Ollama model could not respond.";
            }
        }

        return new AiAttempt(Optional.empty(), failureCode, failureDetail);
    }

    private String callGeminiWithRetry(String model, String systemPrompt, String userPrompt, boolean expectJson) {
        int maxTokens = properties.ai().maxOutputTokens() > 0 ? properties.ai().maxOutputTokens() : 4096;
        Map<String, Object> generationConfig = expectJson
                ? Map.of("temperature", 0.25, "maxOutputTokens", maxTokens, "responseMimeType", "application/json")
                : Map.of("temperature", 0.35, "maxOutputTokens", maxTokens);

        Map<String, Object> payload = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))),
                "generationConfig", generationConfig
        );

        long backoffMs = 600;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                String raw = geminiRestClient.post()
                        .uri("/v1beta/models/{model}:generateContent", model)
                        .header("x-goog-api-key", properties.ai().geminiApiKey().trim())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .body(String.class);

                JsonNode root = objectMapper.readTree(raw);
                JsonNode partsNode = root.path("candidates").path(0).path("content").path("parts");
                StringBuilder textBuilder = new StringBuilder();
                if (partsNode.isArray()) {
                    for (JsonNode part : partsNode) {
                        String t = part.path("text").asText("");
                        if (!t.isBlank()) {
                            if (textBuilder.length() > 0) textBuilder.append("\n");
                            textBuilder.append(t);
                        }
                    }
                }
                String text = textBuilder.toString().trim();
                if (text.isBlank()) {
                    throw StudyBloomException.badRequest("AI_EMPTY_RESPONSE", "AI model returned an empty response.");
                }
                return text;
            } catch (RestClientResponseException ex) {
                int code = ex.getStatusCode().value();
                if ((code == 429 || code == 503) && attempt < 2) {
                    sleepQuietly(backoffMs);
                    backoffMs *= 2;
                    continue;
                }
                throw ex;
            } catch (StudyBloomException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new IllegalStateException("Gemini invocation failed", ex);
            }
        }
        throw new IllegalStateException("Gemini retries exhausted");
    }

    private void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
