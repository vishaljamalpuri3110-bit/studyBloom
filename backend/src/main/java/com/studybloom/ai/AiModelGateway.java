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
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AiModelGateway {

    private static final Logger log = LoggerFactory.getLogger(AiModelGateway.class);
    public static final String DEFAULT_GEMINI_MODEL = "gemini-3.8-flash";
    public static final String FAST_GEMINI_MODEL = "gemini-3.5-flash-lite";
    private static final List<String> FALLBACK_GEMINI_MODELS = List.of(DEFAULT_GEMINI_MODEL, FAST_GEMINI_MODEL);
    private static final Set<String> FAST_JSON_TASKS = Set.of(
            "FLASHCARD_GENERATE",
            "SYLLABUS_DECOMPOSE",
            "PYQ_ANALYZE",
            "QUESTION_GENERATE",
            "NOTES_STRUCTURE"
    );
    private static final Duration MODEL_TIMEOUT_COOLDOWN = Duration.ofMinutes(2);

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
    private final Map<String, Instant> modelCooldownUntil = new ConcurrentHashMap<>();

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
        String key = sanitizedGeminiApiKey();
        return !key.isBlank() && !key.startsWith("your_") && !key.equalsIgnoreCase("disabled");
    }

    private String sanitizedGeminiApiKey() {
        if (properties.ai() == null || properties.ai().geminiApiKey() == null) {
            return "";
        }
        String key = properties.ai().geminiApiKey().trim();
        // Strip accidental surrounding quotes from .env / shell assignment
        if ((key.startsWith("\"") && key.endsWith("\"")) || (key.startsWith("'") && key.endsWith("'"))) {
            key = key.substring(1, key.length() - 1).trim();
        }
        return key.replaceAll("[\\r\\n]+", "");
    }

    public boolean isAnyModelConfigured() {
        return isGeminiConfigured()
                || (properties.ai() != null && properties.ai().ollamaEnabled() && ollamaChatModel.getIfAvailable() != null);
    }

    public String configuredGeminiModel() {
        if (properties.ai() != null && properties.ai().geminiModel() != null && !properties.ai().geminiModel().isBlank()) {
            return properties.ai().geminiModel().trim();
        }
        return DEFAULT_GEMINI_MODEL;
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
            String primaryModel = configuredGeminiModel();
            Set<String> candidateOrder = new LinkedHashSet<>();
            // Route high-throughput structured JSON tasks (e.g. flashcards) to fast model first
            if (taskType != null && FAST_JSON_TASKS.contains(taskType)) {
                candidateOrder.add(FAST_GEMINI_MODEL);
                candidateOrder.add(primaryModel);
            } else {
                candidateOrder.add(primaryModel);
                candidateOrder.addAll(FALLBACK_GEMINI_MODELS);
            }
            candidateOrder.addAll(FALLBACK_GEMINI_MODELS);

            // Defer models that recently timed out so sequential batch items stay fast
            Instant now = Instant.now();
            List<String> modelsToTry = new java.util.ArrayList<>();
            List<String> cooledDown = new java.util.ArrayList<>();
            for (String m : candidateOrder) {
                Instant until = modelCooldownUntil.get(m);
                if (until != null && until.isAfter(now)) {
                    cooledDown.add(m);
                } else {
                    modelsToTry.add(m);
                }
            }
            if (modelsToTry.isEmpty()) {
                modelsToTry.addAll(cooledDown);
            }

            String preferredFirst = modelsToTry.get(0);
            for (String model : modelsToTry) {
                boolean isFallback = !model.equals(preferredFirst);
                long start = System.currentTimeMillis();
                try {
                    String text = callGeminiWithRetry(model, systemPrompt, userPrompt, expectJson);
                    modelCooldownUntil.remove(model);
                    usageTracker.record(userId, taskType, "GEMINI", model,
                            System.currentTimeMillis() - start, true, isFallback ? "FALLBACK_MODEL" : null);
                    return new AiAttempt(Optional.of(new AiResponse(text, "GEMINI", model, isFallback)), null, null);
                } catch (RestClientResponseException ex) {
                    int status = ex.getStatusCode().value();
                    String bodyHint = extractErrorHint(ex.getResponseBodyAsString());
                    log.warn("Gemini HTTP {} for task {} using model {}: {}{}",
                            status, taskType, model, ex.getStatusText(), bodyHint.isBlank() ? "" : " | " + bodyHint);
                    usageTracker.record(userId, taskType, "GEMINI", model,
                            System.currentTimeMillis() - start, false, "HTTP_" + status);
                    if (status == 404) {
                        failureCode = "AI_MODEL_NOT_FOUND";
                        failureDetail = "Gemini model '" + model + "' returned HTTP 404 (deprecated or unavailable). Update APP_AI_GEMINI_MODEL to gemini-3.8-flash or gemini-3.5-flash-lite.";
                        continue; // try supported fallback model
                    }
                    if (status == 400) {
                        failureCode = "AI_BAD_REQUEST";
                        failureDetail = "Gemini rejected the request payload (HTTP 400)" + (bodyHint.isBlank() ? "." : ": " + bodyHint);
                        continue; // try fallback model in case parameter differs
                    }
                    if (status == 429) {
                        failureCode = "AI_RATE_LIMITED";
                        failureDetail = "Gemini rate limit reached temporarily (HTTP 429). Please wait a moment and try again.";
                        continue; // try fallback model quota pool
                    } else if (status == 401 || status == 403) {
                        failureCode = "AI_AUTH_ERROR";
                        failureDetail = "Gemini API key was rejected by Google AI (HTTP " + status + "). Verify GEMINI_API_KEY configuration.";
                        break;
                    } else {
                        failureCode = "AI_UNAVAILABLE";
                        failureDetail = "Gemini returned HTTP " + status + " while generating a response.";
                        if (status >= 500) {
                            continue; // try fallback model on transient 5xx
                        }
                        break;
                    }
                } catch (StudyBloomException ex) {
                    log.warn("Gemini response issue for task {} using model {}: {} - {}",
                            taskType, model, ex.getCode(), ex.getMessage());
                    usageTracker.record(userId, taskType, "GEMINI", model,
                            System.currentTimeMillis() - start, false, ex.getCode());
                    failureCode = ex.getCode();
                    failureDetail = ex.getMessage();
                    if ("AI_EMPTY_RESPONSE".equals(ex.getCode())) {
                        continue; // retry once on fallback model
                    }
                    break;
                } catch (Exception ex) {
                    Throwable root = rootCause(ex);
                    if (isTimeoutOrNetworkException(ex)) {
                        modelCooldownUntil.put(model, Instant.now().plus(MODEL_TIMEOUT_COOLDOWN));
                        log.warn("Gemini timeout/network for task {} using model {}: {} - {} (cooling down 2m, trying fallback)",
                                taskType, model, root.getClass().getSimpleName(), safeMsg(root));
                        usageTracker.record(userId, taskType, "GEMINI", model,
                                System.currentTimeMillis() - start, false, "TIMEOUT");
                        failureCode = "AI_TIMEOUT";
                        failureDetail = "The AI service timed out or could not be reached (" + root.getClass().getSimpleName() + ": " + safeMsg(root) + "). Please try again.";
                        continue; // try faster fallback model
                    }
                    log.warn("Gemini call failed for task {} using model {}: {} - {}",
                            taskType, model, root.getClass().getSimpleName(), safeMsg(root), ex);
                    usageTracker.record(userId, taskType, "GEMINI", model,
                            System.currentTimeMillis() - start, false, root.getClass().getSimpleName());
                    failureCode = "AI_UNAVAILABLE";
                    failureDetail = "The AI service did not respond cleanly (" + root.getClass().getSimpleName() + ": " + safeMsg(root) + ").";
                    continue;
                }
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

    private String callGeminiWithRetry(String model, String systemPrompt, String userPrompt, boolean expectJson) throws Exception {
        int maxTokens = properties.ai() != null && properties.ai().maxOutputTokens() > 0
                ? properties.ai().maxOutputTokens()
                : 4096;
        String apiKey = sanitizedGeminiApiKey();

        Map<String, Object> generationConfig = new java.util.LinkedHashMap<>();
        generationConfig.put("temperature", expectJson ? 0.25 : 0.35);
        generationConfig.put("maxOutputTokens", maxTokens);
        if (expectJson) {
            generationConfig.put("responseMimeType", "application/json");
        }
        // gemini-3.8-flash defaults to MEDIUM thinking which can hit read timeouts; use LOW for responsive UX
        if (model != null && model.startsWith("gemini-3.8")) {
            generationConfig.put("thinkingConfig", Map.of("thinkingLevel", "LOW"));
        }

        Map<String, Object> payload = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt == null ? "" : systemPrompt))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt == null ? "" : userPrompt)))),
                "generationConfig", generationConfig
        );

        long backoffMs = 600;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                String raw = geminiRestClient.post()
                        .uri("/v1beta/models/{model}:generateContent", model)
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .body(String.class);

                if (raw == null || raw.isBlank()) {
                    throw StudyBloomException.badRequest("AI_EMPTY_RESPONSE", "Gemini returned an empty HTTP body.");
                }

                JsonNode root = objectMapper.readTree(raw);
                String blockReason = root.path("promptFeedback").path("blockReason").asText("");
                if (!blockReason.isBlank()) {
                    throw StudyBloomException.badRequest("AI_SAFETY_BLOCKED",
                            "The request could not be answered because the AI safety filter blocked it (" + blockReason + "). Try rephrasing.");
                }
                JsonNode firstCandidate = root.path("candidates").path(0);
                String finishReason = firstCandidate.path("finishReason").asText("");
                JsonNode partsNode = firstCandidate.path("content").path("parts");
                StringBuilder textBuilder = new StringBuilder();
                if (partsNode.isArray()) {
                    for (JsonNode part : partsNode) {
                        // Skip internal thinking/reasoning parts so structured JSON responses stay valid
                        if (part.path("thought").asBoolean(false)) {
                            continue;
                        }
                        String t = part.path("text").asText("");
                        if (!t.isBlank()) {
                            if (textBuilder.length() > 0) textBuilder.append("\n");
                            textBuilder.append(t);
                        }
                    }
                }
                String text = textBuilder.toString().trim();
                if (text.isBlank()) {
                    if ("SAFETY".equalsIgnoreCase(finishReason) || "RECITATION".equalsIgnoreCase(finishReason)) {
                        throw StudyBloomException.badRequest("AI_SAFETY_BLOCKED",
                                "Gemini withheld the response (" + finishReason + "). Try asking the question differently.");
                    }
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
            } catch (ResourceAccessException | StudyBloomException ex) {
                throw ex;
            }
        }
        throw new IllegalStateException("Gemini retries exhausted");
    }

    private static boolean isTimeoutOrNetworkException(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            if (cur instanceof ResourceAccessException
                    || cur instanceof SocketTimeoutException
                    || cur instanceof ConnectException
                    || cur instanceof java.net.http.HttpTimeoutException) {
                return true;
            }
            if (cur.getCause() == cur) break;
            cur = cur.getCause();
        }
        return false;
    }

    private String extractErrorHint(String body) {
        if (body == null || body.isBlank()) return "";
        try {
            JsonNode msg = objectMapper.readTree(body).path("error").path("message");
            if (!msg.isMissingNode() && !msg.asText("").isBlank()) {
                return clip(msg.asText("").replaceAll("\\s+", " ").trim(), 240);
            }
        } catch (Exception ignored) {
            // Fall through to raw trimmed snippet
        }
        return clip(body.replaceAll("\\s+", " ").trim(), 200);
    }

    private static Throwable rootCause(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur;
    }

    private static String safeMsg(Throwable t) {
        String m = t.getMessage();
        return (m == null || m.isBlank()) ? "no detail" : clip(m.replaceAll("\\s+", " ").trim(), 240);
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    private void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
