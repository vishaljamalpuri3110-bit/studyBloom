package com.studybloom.coder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class JdoodleExecutionProvider implements CodeExecutionProvider {

    private static final Logger log = LoggerFactory.getLogger(JdoodleExecutionProvider.class);

    private static final List<RuntimeLanguage> CACHED_LANGUAGES = List.of(
            new RuntimeLanguage("java", "Java 21 (JDK)", "java", "5", "java"),
            new RuntimeLanguage("python3", "Python 3", "python3", "4", "python"),
            new RuntimeLanguage("cpp17", "C++ 17 (g++)", "cpp17", "1", "cpp"),
            new RuntimeLanguage("nodejs", "JavaScript (Node.js)", "nodejs", "4", "javascript"),
            new RuntimeLanguage("c", "C (GCC)", "c", "5", "c")
    );

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public JdoodleExecutionProvider(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;

        String baseUrl = properties.jdoodle() != null && properties.jdoodle().baseUrl() != null
                && !properties.jdoodle().baseUrl().isBlank()
                ? properties.jdoodle().baseUrl()
                : "https://api.jdoodle.com/v1";

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(8));
        factory.setReadTimeout(Duration.ofSeconds(20));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public List<RuntimeLanguage> supportedLanguages() {
        return CACHED_LANGUAGES;
    }

    public boolean isConfigured() {
        return properties.jdoodle() != null
                && properties.jdoodle().clientId() != null
                && !properties.jdoodle().clientId().isBlank()
                && !properties.jdoodle().clientId().startsWith("your_")
                && properties.jdoodle().clientSecret() != null
                && !properties.jdoodle().clientSecret().isBlank()
                && !properties.jdoodle().clientSecret().startsWith("your_");
    }

    @Override
    public ExecutionResult execute(ExecutionRequest request) {
        RuntimeLanguage lang = CACHED_LANGUAGES.stream()
                .filter(l -> l.key().equalsIgnoreCase(request.languageKey()))
                .findFirst()
                .orElse(CACHED_LANGUAGES.get(0));

        if (!isConfigured()) {
            return new ExecutionResult(
                    false,
                    false,
                    false,
                    "UNCONFIGURED",
                    "",
                    "JDoodle Compiler API credentials (JDOODLE_CLIENT_ID / JDOODLE_CLIENT_SECRET) are not configured on the backend.",
                    null,
                    null
            );
        }

        Map<String, Object> body = Map.of(
                "clientId", properties.jdoodle().clientId(),
                "clientSecret", properties.jdoodle().clientSecret(),
                "script", request.sourceCode(),
                "stdin", request.stdin() != null ? request.stdin() : "",
                "language", lang.jdoodleLanguage(),
                "versionIndex", lang.versionIndex()
        );

        try {
            String raw = restClient.post()
                    .uri("/execute")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode node = objectMapper.readTree(raw);
            int statusCode = node.path("statusCode").asInt(200);
            String output = node.path("output").asText("");
            String cpuTime = node.path("cpuTime").isMissingNode() || node.path("cpuTime").isNull()
                    ? null : node.path("cpuTime").asText();
            String memory = node.path("memory").isMissingNode() || node.path("memory").isNull()
                    ? null : node.path("memory").asText();
            String error = node.path("error").asText("");

            if (statusCode == 429 || output.toLowerCase().contains("daily limit") || error.toLowerCase().contains("credit")) {
                return new ExecutionResult(false, false, true, "QUOTA_EXHAUSTED", "",
                        "JDoodle daily API execution credits are exhausted.", cpuTime, memory);
            }
            if (statusCode >= 400 || !error.isBlank()) {
                return new ExecutionResult(false, false, false, "EXECUTION_ERROR",
                        output, !error.isBlank() ? error : output, cpuTime, memory);
            }

            boolean hasCompileOrRuntimeErr = output.contains("error:") || output.contains("Exception in thread")
                    || output.contains("Traceback (most recent call last)");

            return new ExecutionResult(
                    true,
                    false,
                    false,
                    hasCompileOrRuntimeErr ? "RUNTIME_OR_COMPILE_ERROR" : "SUCCESS",
                    output,
                    hasCompileOrRuntimeErr ? output : "",
                    cpuTime,
                    memory
            );
        } catch (ResourceAccessException ex) {
            return new ExecutionResult(false, true, false, "TIMEOUT", "",
                    "Code execution timed out while waiting for JDoodle.", null, null);
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            if (code == 429 || code == 402) {
                return new ExecutionResult(false, false, true, "QUOTA_EXHAUSTED", "",
                        "JDoodle API credit quota reached. Please try again tomorrow.", null, null);
            }
            log.warn("JDoodle HTTP error {}: {}", code, ex.getMessage());
            return new ExecutionResult(false, false, false, "PROVIDER_ERROR", "",
                    "Remote execution service returned status " + code + ".", null, null);
        } catch (Exception ex) {
            log.warn("JDoodle execution failed: {}", ex.getMessage());
            return new ExecutionResult(false, false, false, "PROVIDER_ERROR", "",
                    "Remote execution failed: " + ex.getMessage(), null, null);
        }
    }
}
