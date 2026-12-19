package com.studybloom.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String frontendUrl,
        List<String> corsAllowedOrigins,
        String oauth2RedirectUri,
        MailProperties mail,
        AiProperties ai,
        JdoodleProperties jdoodle,
        OcrProperties ocr
) {
    public record MailProperties(boolean enabled, String from) {}

    public record AiProperties(
            String geminiApiKey,
            String geminiModel,
            int timeoutSeconds,
            int maxOutputTokens,
            boolean ollamaEnabled,
            int embeddingDimension,
            int ragTopK,
            double ragMinSimilarity
    ) {}

    public record JdoodleProperties(
            String baseUrl,
            String clientId,
            String clientSecret,
            int dailyQuotaPerStudent
    ) {}

    public record OcrProperties(String serviceUrl) {}
}
